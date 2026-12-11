package api

import (
	"bytes"
	"context"
	"crypto/aes"
	"crypto/cipher"
	"crypto/rand"
	"crypto/sha256"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"mime/multipart"
	"net/http"
	"os"
	"strconv"
	"strings"
	"sync"
	"time"
	"unicode/utf8"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

// registerService 是客服模块唯一入口：建表 + 注册路由 + 起归档协程。
func (s *Server) registerService(m *http.ServeMux) {
	if err := s.initServiceTables(); err != nil {
		log.Printf("[service] init tables: %v", err)
	}

	m.HandleFunc("GET /api/v1/service/agents", s.serviceAgents)
	m.HandleFunc("GET /api/v1/service/chat", s.serviceChat)
	m.HandleFunc("POST /api/v1/service/chat", s.serviceSend)
	m.HandleFunc("DELETE /api/v1/service/chat/{id}", s.serviceRevoke)
	m.HandleFunc("POST /api/v1/service/upload", s.serviceUpload)
	m.HandleFunc("GET /api/v1/service/inbox", s.serviceInbox)
	m.HandleFunc("GET /api/v1/service/inbox/messages", s.serviceInboxMessages)
	m.HandleFunc("POST /api/v1/service/inbox/reply", s.serviceInboxReply)

	m.HandleFunc("GET /api/admin/service/agents", s.requireAdmin(s.adminServiceAgents))
	m.HandleFunc("POST /api/admin/service/agents", s.requireAdmin(s.adminSetAgent))
	m.HandleFunc("DELETE /api/admin/service/agents/{user_id}", s.requireAdmin(s.adminDelAgent))
	m.HandleFunc("GET /api/admin/service/threads", s.requireAdmin(s.adminServiceThreads))
	m.HandleFunc("GET /api/admin/service/messages", s.requireAdmin(s.adminServiceMessages))
	m.HandleFunc("POST /api/admin/service/reply", s.requireAdmin(s.adminServiceReply))

	go s.serviceArchiveLoop()
	go s.serviceAutoReplyLoop()
}

// ------------------------------------------------------------------ 工具

type svcUser struct {
	ID int64
}

func (s *Server) serviceAuth(r *http.Request) (svcUser, bool) {
	tok := svcBearer(r.Header.Get("Authorization"))
	if tok == "" {
		return svcUser{}, false
	}
	var u svcUser
	err := s.Store.DB.QueryRow(
		`SELECT u.id FROM user_tokens t JOIN users u ON u.id = t.user_id WHERE t.token = ? AND u.banned = 0`, tok,
	).Scan(&u.ID)
	if err != nil {
		return svcUser{}, false
	}
	_, _ = s.Store.DB.Exec(`UPDATE users SET last_seen = ? WHERE id = ?`, nowISO(), u.ID)
	return u, true
}

// svcBearer 与 Python 的 _token_of 一致：有 Bearer 前缀就取令牌，否则整串当令牌。
func svcBearer(h string) string {
	h = strings.TrimSpace(h)
	if h == "" {
		return ""
	}
	if i := strings.IndexFunc(h, func(c rune) bool { return c == ' ' || c == '\t' }); i > 0 {
		if strings.EqualFold(h[:i], "bearer") {
			return strings.TrimSpace(h[i:])
		}
	}
	return h
}

func svcQQ(email string) string {
	p := email
	if i := strings.Index(p, "@"); i >= 0 {
		p = p[:i]
	}
	if p == "" {
		return ""
	}
	for _, c := range p {
		if c < '0' || c > '9' {
			return ""
		}
	}
	return p
}

func svcAvatar(email string) string {
	if qq := svcQQ(email); qq != "" {
		return "https://q1.qlogo.cn/g?b=sdk&nk=" + qq + "&s=640"
	}
	return ""
}

// svcNickOrDefault 等价 Python 的 _nick_or_default(email, nick)。
func svcNickOrDefault(email, nick string) string {
	if nick = strings.TrimSpace(nick); nick != "" {
		return svcTrunc(nick, 16)
	}
	p := email
	if i := strings.Index(p, "@"); i >= 0 {
		p = p[:i]
	}
	return svcTrunc(p, 16)
}

// svcNick 等价 Python 的 _nick_of(nick, email)。
func svcNick(nick, email string) string {
	if nick != "" {
		return nick
	}
	if i := strings.Index(email, "@"); i >= 0 {
		return email[:i]
	}
	return email
}

// svcTrunc 按字符（不是字节）截断，和 Python 的 body[:80] 一致。
func svcTrunc(s string, n int) string {
	if utf8.RuneCountInString(s) <= n {
		return s
	}
	return string([]rune(s)[:n])
}

func svcQueryInt(r *http.Request, key string, def int64) int64 {
	v, err := strconv.ParseInt(strings.TrimSpace(r.URL.Query().Get(key)), 10, 64)
	if err != nil {
		return def
	}
	return v
}

func svcClamp(v, lo, hi int64) int64 {
	if v < lo {
		return lo
	}
	if v > hi {
		return hi
	}
	return v
}

func svcDecode(w http.ResponseWriter, r *http.Request, v any) bool {
	r.Body = http.MaxBytesReader(w, r.Body, 1<<20)
	if err := json.NewDecoder(r.Body).Decode(v); err != nil {
		fail(w, http.StatusBadRequest, "请求格式错误")
		return false
	}
	return true
}

// svcCheckBody 做 Python Field(min_length=1, max_length=2000) 的校验。
func svcCheckBody(w http.ResponseWriter, body string) (string, bool) {
	body = strings.TrimSpace(body)
	if body == "" {
		fail(w, http.StatusBadRequest, "消息不能为空")
		return "", false
	}
	if utf8.RuneCountInString(body) > 2000 {
		fail(w, http.StatusUnprocessableEntity, "消息不能超过 2000 字")
		return "", false
	}
	return body, true
}

// ------------------------------------------------------------------ 数据结构

type svcAgentPublic struct {
	ID     int64  `json:"id"`
	Nick   string `json:"nick"`
	Avatar string `json:"avatar"`
	Online bool   `json:"online"`
}

type svcAgentItem struct {
	svcAgentPublic
	Unread      int64  `json:"unread"`
	LastMessage string `json:"last_message"`
}

type svcChatItem struct {
	ID        int64  `json:"id"`
	Sender    string `json:"sender"`
	Body      string `json:"body"`
	Kind      string `json:"kind"`
	MediaURL  string `json:"media_url"`
	CreatedAt string `json:"created_at"`
	Read      int    `json:"read"`
}

type svcInboxItem struct {
	ThreadID    int64  `json:"thread_id"`
	UserID      int64  `json:"user_id"`
	Nick        string `json:"nick"`
	Avatar      string `json:"avatar"`
	LastMessage string `json:"last_message"`
	Unread      int64  `json:"unread"`
	UpdatedAt   string `json:"updated_at"`
}

type svcAdminAgent struct {
	svcAgentPublic
	SortOrder int64  `json:"sort_order"`
	Email     string `json:"email"`
	CreatedAt string `json:"created_at"`
}

type svcAdminThread struct {
	ID          int64  `json:"id"`
	UserID      int64  `json:"user_id"`
	AgentID     int64  `json:"agent_id"`
	UserNick    string `json:"user_nick"`
	AgentNick   string `json:"agent_nick"`
	LastMessage string `json:"last_message"`
	Unread      int64  `json:"unread"`
	UpdatedAt   string `json:"updated_at"`
}

// svcAgentOr404 取客服资料（含 users 表字段）；ErrNoRows 表示客服不存在。
func (s *Server) svcAgentOr404(agentID int64) (svcAgentPublic, error) {
	var (
		a           svcAgentPublic
		lastSeen    int64
		email, nick string
	)
	err := s.Store.DB.QueryRow(
		`SELECT a.user_id, u.last_seen_at, u.email, u.nick FROM service_agents a
		 JOIN users u ON u.id = a.user_id WHERE a.user_id = ?`,
		agentID,
	).Scan(&a.ID, &lastSeen, &email, &nick)
	if err != nil {
		return a, err
	}
	a.Nick = svcNickOrDefault(email, nick)
	a.Avatar = svcAvatar(email)
	a.Online = onlineAt(lastSeen, time.Now().Unix())
	return a, nil
}

func svcAgentErr(w http.ResponseWriter, err error) {
	if errors.Is(err, sql.ErrNoRows) {
		fail(w, http.StatusNotFound, "客服不存在")
		return
	}
	fail(w, http.StatusInternalServerError, "读取客服失败")
}

// svcMsgPayload 解析正文 + 可选的图片消息：kind=image 且 media_url 非空时允许正文为空。
func svcMsgPayload(w http.ResponseWriter, body, kind, mediaURL string) (string, string, string, bool) {
	mediaURL = strings.TrimSpace(mediaURL)
	if kind == "image" && mediaURL != "" {
		return svcTrunc(strings.TrimSpace(body), 2000), "image", mediaURL, true
	}
	b, ok := svcCheckBody(w, body)
	return b, "text", "", ok
}

// svcMsgPreview 是会话列表里那行摘要；纯图片消息没有正文。
func svcMsgPreview(body string) string {
	if body == "" {
		return "[图片]"
	}
	return svcTrunc(body, 80)
}

// svcInsertMessage 等价 Python 的 _insert_service_message：发件人自己那边已读。
func svcInsertMessage(ex execer, threadID int64, sender, body, kind, mediaURL, t string) (int64, error) {
	readUser, readAgent := 0, 1
	if sender == "user" {
		readUser, readAgent = 1, 0
	}
	res, err := ex.Exec(
		`INSERT INTO service_messages(thread_id, sender, body, kind, media_url, read_user, read_agent, created_at)
		 VALUES (?,?,?,?,?,?,?,?)`,
		threadID, sender, body, kind, mediaURL, readUser, readAgent, t,
	)
	if err != nil {
		return 0, err
	}
	return res.LastInsertId()
}

type execer interface {
	Exec(query string, args ...any) (sql.Result, error)
}

// ------------------------------------------------------------------ 用户侧

func (s *Server) serviceAgents(w http.ResponseWriter, r *http.Request) {
	var (
		me    svcUser
		hasMe bool
	)
	if strings.TrimSpace(r.Header.Get("Authorization")) != "" {
		me, hasMe = s.serviceAuth(r)
	}

	rows, err := s.Store.DB.Query(
		`SELECT a.user_id, u.last_seen_at, u.email, u.nick FROM service_agents a
		 JOIN users u ON u.id = a.user_id ORDER BY a.sort_order ASC, a.user_id ASC`,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取客服失败")
		return
	}
	type agentRow struct {
		id       int64
		lastSeen int64
		email    string
		nick     string
	}
	var list []agentRow
	for rows.Next() {
		var a agentRow
		if err := rows.Scan(&a.id, &a.lastSeen, &a.email, &a.nick); err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取客服失败")
			return
		}
		list = append(list, a)
	}
	rows.Close()

	unread := map[int64]int64{}
	last := map[int64]string{}
	isAgent := false
	if hasMe {
		var one int
		isAgent = s.Store.DB.QueryRow(`SELECT 1 FROM service_agents WHERE user_id = ?`, me.ID).Scan(&one) == nil
		trows, err := s.Store.DB.Query(
			`SELECT agent_id, unread_user, last_message FROM service_threads WHERE user_id = ?`, me.ID,
		)
		if err == nil {
			for trows.Next() {
				var aid, n int64
				var m string
				if trows.Scan(&aid, &n, &m) == nil {
					unread[aid] = n
					last[aid] = m
				}
			}
			trows.Close()
		}
	}

	items := []svcAgentItem{}
	now := time.Now().Unix()
	for _, a := range list {
		items = append(items, svcAgentItem{
			svcAgentPublic: svcAgentPublic{
				ID:     a.id,
				Nick:   svcNickOrDefault(a.email, a.nick),
				Avatar: svcAvatar(a.email),
				Online: onlineAt(a.lastSeen, now),
			},
			Unread:      unread[a.id],
			LastMessage: last[a.id],
		})
	}

	data := map[string]any{"ok": true, "items": items}
	if hasMe {
		data["me"] = map[string]any{"id": me.ID, "is_agent": isAgent}
	}
	writeJSON(w, http.StatusOK, data)
}

func (s *Server) serviceChat(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	agentID := svcQueryInt(r, "agent_id", 0)
	afterID := svcQueryInt(r, "after_id", 0)

	agent, err := s.svcAgentOr404(agentID)
	if err != nil {
		svcAgentErr(w, err)
		return
	}

	var (
		threadID      int64
		readAgentUpto int64
	)
	err = s.Store.DB.QueryRow(
		`SELECT id, read_agent_upto FROM service_threads WHERE user_id = ? AND agent_id = ?`,
		me.ID, agentID,
	).Scan(&threadID, &readAgentUpto)
	if errors.Is(err, sql.ErrNoRows) {
		writeJSON(w, http.StatusOK, map[string]any{
			"ok": true, "thread_id": 0, "items": []svcChatItem{}, "agent": agent,
		})
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取会话失败")
		return
	}

	items := []svcChatItem{}
	rows, err := s.Store.DB.Query(
		`SELECT id, sender, body, kind, media_url, read_agent, created_at FROM service_messages
		 WHERE thread_id = ? AND id > ? ORDER BY id`,
		threadID, afterID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取消息失败")
		return
	}
	for rows.Next() {
		var it svcChatItem
		var readAgent int
		if err := rows.Scan(&it.ID, &it.Sender, &it.Body, &it.Kind, &it.MediaURL, &readAgent, &it.CreatedAt); err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取消息失败")
			return
		}
		if it.Sender == "agent" {
			it.Read = 1
		} else {
			it.Read = readAgent
		}
		items = append(items, it)
	}
	rows.Close()

	var upto int64
	_ = s.Store.DB.QueryRow(
		`SELECT COALESCE(MAX(id), 0) FROM service_messages WHERE thread_id = ? AND sender = 'agent'`, threadID,
	).Scan(&upto)
	_, _ = s.Store.DB.Exec(`UPDATE service_messages SET read_user = 1 WHERE thread_id = ? AND sender = 'agent'`, threadID)
	_, _ = s.Store.DB.Exec(`UPDATE service_threads SET unread_user = 0, read_user_upto = ? WHERE id = ?`, upto, threadID)

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "thread_id": threadID, "agent": agent, "read_upto": readAgentUpto, "items": items,
	})
}

func (s *Server) serviceSend(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	var in struct {
		AgentID  int64  `json:"agent_id"`
		Body     string `json:"body"`
		Kind     string `json:"kind"`
		MediaURL string `json:"media_url"`
	}
	if !svcDecode(w, r, &in) {
		return
	}
	body, kind, mediaURL, ok := svcMsgPayload(w, in.Body, in.Kind, in.MediaURL)
	if !ok {
		return
	}
	preview := svcMsgPreview(body)
	t := nowISO()

	agent, err := s.svcAgentOr404(in.AgentID)
	if err != nil {
		svcAgentErr(w, err)
		return
	}

	tx, err := s.Store.DB.Begin()
	if err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	defer tx.Rollback()

	var threadID int64
	err = tx.QueryRow(`SELECT id FROM service_threads WHERE user_id = ? AND agent_id = ?`, me.ID, in.AgentID).Scan(&threadID)
	switch {
	case errors.Is(err, sql.ErrNoRows):
		res, err := tx.Exec(
			`INSERT INTO service_threads(user_id, agent_id, last_message, unread_user, unread_agent, created_at, updated_at)
			 VALUES (?,?,?,0,1,?,?)`,
			me.ID, in.AgentID, svcTrunc(preview, 80), t, t,
		)
		if err != nil {
			fail(w, http.StatusInternalServerError, "发送失败")
			return
		}
		threadID, _ = res.LastInsertId()
	case err != nil:
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	default:
		if _, err := tx.Exec(
			`UPDATE service_threads SET last_message=?, unread_agent=unread_agent+1, updated_at=? WHERE id=?`,
			svcTrunc(preview, 80), t, threadID,
		); err != nil {
			fail(w, http.StatusInternalServerError, "发送失败")
			return
		}
	}

	msgID, err := svcInsertMessage(tx, threadID, "user", body, kind, mediaURL, t)
	if err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if err := tx.Commit(); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	// 客服离线时立刻回一条提示，不等后台扫描的延迟。
	if cfg := s.svcAutoReplyConfig(); cfg.WhenOffline && !agent.Online {
		s.svcAutoReply(threadID, cfg, 0)
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "thread_id": threadID, "id": msgID})
}

var svcChatImageExt = map[string]string{"image/png": "png", "image/jpeg": "jpg", "image/webp": "webp"}

// serviceUpload 收聊天图片：png/jpg/webp、≤8MB，走和归档同一套 S3 客户端。
func (s *Server) serviceUpload(w http.ResponseWriter, r *http.Request) {
	if _, ok := s.serviceAuth(r); !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	r.Body = http.MaxBytesReader(w, r.Body, 9<<20) // 8MB 图 + multipart 头
	mr, err := r.MultipartReader()
	if err != nil {
		fail(w, http.StatusBadRequest, "上传内容解析失败")
		return
	}
	var part *multipart.Part
	for {
		p, err := mr.NextPart()
		if err != nil {
			fail(w, http.StatusBadRequest, "上传内容解析失败")
			return
		}
		if p.FormName() == "file" {
			part = p
			break
		}
		p.Close()
	}
	defer part.Close()

	mime := strings.ToLower(strings.TrimSpace(strings.Split(part.Header.Get("Content-Type"), ";")[0]))
	ext, ok := svcChatImageExt[mime]
	if !ok {
		fail(w, http.StatusBadRequest, "只支持 PNG / JPG / WEBP")
		return
	}
	data, err := io.ReadAll(io.LimitReader(part, 8<<20+1))
	if err != nil {
		fail(w, http.StatusBadRequest, "读取上传内容失败")
		return
	}
	if len(data) > 8<<20 {
		fail(w, http.StatusRequestEntityTooLarge, "图片太大了，8MB 以内")
		return
	}
	if len(data) == 0 {
		fail(w, http.StatusBadRequest, "空文件")
		return
	}

	cfg := svcArchiveConfig()
	cli := svcS3Client(cfg)
	if cli == nil {
		fail(w, http.StatusInternalServerError, "对象存储没配置")
		return
	}
	sum := sha256.Sum256(data)
	key := fmt.Sprintf("xiaoyu/chat/%x.%s", sum[:6], ext)
	ctx, cancel := context.WithTimeout(r.Context(), 30*time.Second)
	defer cancel()
	if _, err := cli.PutObject(ctx, &s3.PutObjectInput{
		Bucket:      aws.String(cfg.bucket),
		Key:         aws.String(key),
		Body:        bytes.NewReader(data),
		ContentType: aws.String(mime),
	}); err != nil {
		fail(w, http.StatusBadGateway, "上传对象存储失败："+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "url": cfg.publicBase + "/" + key})
}

// serviceRevoke 撤回自己的消息：正文清空、标记 revoked、图片地址清掉。
func (s *Server) serviceRevoke(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	id, err := strconv.ParseInt(r.PathValue("id"), 10, 64)
	if err != nil || id <= 0 {
		fail(w, http.StatusNotFound, "消息不存在")
		return
	}
	res, err := s.Store.DB.Exec(
		`UPDATE service_messages SET body='', kind='revoked', media_url=''
		 WHERE id=? AND sender='user'
		   AND thread_id IN (SELECT id FROM service_threads WHERE user_id=?)`, id, me.ID)
	if err != nil {
		fail(w, http.StatusInternalServerError, "撤回失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "消息不存在或不能撤回")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) serviceInbox(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	var one int
	if err := s.Store.DB.QueryRow(`SELECT 1 FROM service_agents WHERE user_id = ?`, me.ID).Scan(&one); err != nil {
		fail(w, http.StatusForbidden, "你不是客服")
		return
	}
	rows, err := s.Store.DB.Query(
		`SELECT t.id, t.user_id, t.last_message, t.unread_agent, t.updated_at, u.email, u.nick
		 FROM service_threads t JOIN users u ON u.id = t.user_id
		 WHERE t.agent_id = ? ORDER BY t.updated_at DESC LIMIT 100`,
		me.ID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取会话失败")
		return
	}
	defer rows.Close()
	items := []svcInboxItem{}
	for rows.Next() {
		var it svcInboxItem
		var email, nick string
		if err := rows.Scan(&it.ThreadID, &it.UserID, &it.LastMessage, &it.Unread, &it.UpdatedAt, &email, &nick); err != nil {
			fail(w, http.StatusInternalServerError, "读取会话失败")
			return
		}
		it.Nick = svcNickOrDefault(email, nick)
		it.Avatar = svcAvatar(email)
		items = append(items, it)
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

// svcThreadForAgent 读会话并确认它属于 me；"会话不存在" 由调用方回 404。
func (s *Server) svcThreadForAgent(threadID, agentID int64) (readUpto int64, ok bool, err error) {
	var owner int64
	err = s.Store.DB.QueryRow(
		`SELECT agent_id, read_user_upto FROM service_threads WHERE id = ?`, threadID,
	).Scan(&owner, &readUpto)
	if err != nil {
		return 0, false, err
	}
	return readUpto, owner == agentID, nil
}

func (s *Server) serviceInboxMessages(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	threadID := svcQueryInt(r, "thread_id", 0)
	afterID := svcQueryInt(r, "after_id", 0)

	readUpto, mine, err := s.svcThreadForAgent(threadID, me.ID)
	if err != nil || !mine {
		fail(w, http.StatusNotFound, "会话不存在")
		return
	}

	items := []svcChatItem{}
	rows, err := s.Store.DB.Query(
		`SELECT id, sender, body, kind, media_url, read_user, created_at FROM service_messages
		 WHERE thread_id = ? AND id > ? ORDER BY id`,
		threadID, afterID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取消息失败")
		return
	}
	for rows.Next() {
		var it svcChatItem
		var readUser int
		if err := rows.Scan(&it.ID, &it.Sender, &it.Body, &it.Kind, &it.MediaURL, &readUser, &it.CreatedAt); err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取消息失败")
			return
		}
		if it.Sender == "user" {
			it.Read = 1
		} else {
			it.Read = readUser
		}
		items = append(items, it)
	}
	rows.Close()

	var upto int64
	_ = s.Store.DB.QueryRow(
		`SELECT COALESCE(MAX(id), 0) FROM service_messages WHERE thread_id = ? AND sender = 'user'`, threadID,
	).Scan(&upto)
	_, _ = s.Store.DB.Exec(`UPDATE service_messages SET read_agent = 1 WHERE thread_id = ? AND sender = 'user'`, threadID)
	_, _ = s.Store.DB.Exec(`UPDATE service_threads SET unread_agent = 0, read_agent_upto = ? WHERE id = ?`, upto, threadID)

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "thread_id": threadID, "read_upto": readUpto, "items": items,
	})
}

func (s *Server) serviceInboxReply(w http.ResponseWriter, r *http.Request) {
	me, ok := s.serviceAuth(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	var in struct {
		ThreadID int64  `json:"thread_id"`
		Body     string `json:"body"`
		Kind     string `json:"kind"`
		MediaURL string `json:"media_url"`
	}
	if !svcDecode(w, r, &in) {
		return
	}
	body, kind, mediaURL, ok := svcMsgPayload(w, in.Body, in.Kind, in.MediaURL)
	if !ok {
		return
	}
	preview := svcMsgPreview(body)
	if _, mine, err := s.svcThreadForAgent(in.ThreadID, me.ID); err != nil || !mine {
		fail(w, http.StatusNotFound, "会话不存在")
		return
	}
	t := nowISO()

	tx, err := s.Store.DB.Begin()
	if err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	defer tx.Rollback()
	msgID, err := svcInsertMessage(tx, in.ThreadID, "agent", body, kind, mediaURL, t)
	if err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if _, err := tx.Exec(
		`UPDATE service_threads SET last_message=?, unread_user=unread_user+1, updated_at=?, auto_replied_at=0 WHERE id=?`,
		preview, t, in.ThreadID,
	); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if err := tx.Commit(); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "id": msgID})
}

// ------------------------------------------------------------------ 后台

func (s *Server) adminServiceAgents(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(
		`SELECT a.user_id, a.sort_order, u.last_seen_at, a.created_at, u.email, u.nick
		 FROM service_agents a JOIN users u ON u.id = a.user_id
		 ORDER BY a.sort_order ASC, a.user_id ASC`,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取客服失败")
		return
	}
	defer rows.Close()
	items := []svcAdminAgent{}
	now := time.Now().Unix()
	for rows.Next() {
		var (
			it       svcAdminAgent
			lastSeen int64
			email    string
			nick     string
		)
		if err := rows.Scan(&it.ID, &it.SortOrder, &lastSeen, &it.CreatedAt, &email, &nick); err != nil {
			fail(w, http.StatusInternalServerError, "读取客服失败")
			return
		}
		it.Nick = svcNickOrDefault(email, nick)
		it.Avatar = svcAvatar(email)
		it.Online = onlineAt(lastSeen, now)
		it.Email = email
		items = append(items, it)
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

func (s *Server) adminSetAgent(w http.ResponseWriter, r *http.Request) {
	var in struct {
		UserID    int64 `json:"user_id"`
		SortOrder int64 `json:"sort_order"`
		Online    *bool `json:"online"`
	}
	if !svcDecode(w, r, &in) {
		return
	}
	if in.SortOrder < 0 || in.SortOrder > 99999 {
		fail(w, http.StatusUnprocessableEntity, "sort_order 超出范围")
		return
	}
	online := true
	if in.Online != nil {
		online = *in.Online
	}

	var one int
	if err := s.Store.DB.QueryRow(`SELECT 1 FROM users WHERE id = ?`, in.UserID).Scan(&one); err != nil {
		if errors.Is(err, sql.ErrNoRows) {
			fail(w, http.StatusNotFound, "用户不存在")
			return
		}
		fail(w, http.StatusInternalServerError, "读取用户失败")
		return
	}

	onlineInt := 0
	if online {
		onlineInt = 1
	}
	if _, err := s.Store.DB.Exec(
		`INSERT INTO service_agents(user_id, sort_order, online, created_at) VALUES (?,?,?,?)
		 ON CONFLICT(user_id) DO UPDATE SET sort_order=excluded.sort_order, online=excluded.online`,
		in.UserID, in.SortOrder, onlineInt, nowISO(),
	); err != nil {
		fail(w, http.StatusInternalServerError, "设置客服失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminDelAgent(w http.ResponseWriter, r *http.Request) {
	userID, err := strconv.ParseInt(r.PathValue("user_id"), 10, 64)
	if err != nil {
		fail(w, http.StatusUnprocessableEntity, "user_id 无效")
		return
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM service_agents WHERE user_id = ?`, userID); err != nil {
		fail(w, http.StatusInternalServerError, "删除客服失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminServiceThreads(w http.ResponseWriter, r *http.Request) {
	limit := svcClamp(svcQueryInt(r, "limit", 100), 1, 300)
	rows, err := s.Store.DB.Query(
		`SELECT t.id, t.user_id, t.agent_id, t.last_message, t.unread_agent, t.updated_at,
		        u.nick, u.email, a.nick, a.email
		 FROM service_threads t JOIN users u ON u.id = t.user_id
		 JOIN users a ON a.id = t.agent_id ORDER BY t.updated_at DESC LIMIT ?`,
		limit,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取会话失败")
		return
	}
	defer rows.Close()
	items := []svcAdminThread{}
	for rows.Next() {
		var (
			it                    svcAdminThread
			userNick, userEmail   string
			agentNick, agentEmail string
		)
		if err := rows.Scan(&it.ID, &it.UserID, &it.AgentID, &it.LastMessage, &it.Unread,
			&it.UpdatedAt, &userNick, &userEmail, &agentNick, &agentEmail); err != nil {
			fail(w, http.StatusInternalServerError, "读取会话失败")
			return
		}
		it.UserNick = svcNick(userNick, userEmail)
		it.AgentNick = svcNick(agentNick, agentEmail)
		items = append(items, it)
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

func (s *Server) adminServiceMessages(w http.ResponseWriter, r *http.Request) {
	threadID := svcQueryInt(r, "thread_id", 0)
	var one int
	if err := s.Store.DB.QueryRow(`SELECT 1 FROM service_threads WHERE id = ?`, threadID).Scan(&one); err != nil {
		if errors.Is(err, sql.ErrNoRows) {
			fail(w, http.StatusNotFound, "会话不存在")
			return
		}
		fail(w, http.StatusInternalServerError, "读取会话失败")
		return
	}

	items := []svcChatItem{}
	rows, err := s.Store.DB.Query(
		`SELECT id, sender, body, kind, media_url, read_user, created_at FROM service_messages
		 WHERE thread_id = ? ORDER BY id`, threadID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取消息失败")
		return
	}
	for rows.Next() {
		var it svcChatItem
		var readUser int
		if err := rows.Scan(&it.ID, &it.Sender, &it.Body, &it.Kind, &it.MediaURL, &readUser, &it.CreatedAt); err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取消息失败")
			return
		}
		if it.Sender == "user" {
			it.Read = 1
		} else {
			it.Read = readUser
		}
		items = append(items, it)
	}
	rows.Close()

	var upto int64
	_ = s.Store.DB.QueryRow(
		`SELECT COALESCE(MAX(id), 0) FROM service_messages WHERE thread_id=? AND sender='user'`, threadID,
	).Scan(&upto)
	_, _ = s.Store.DB.Exec(`UPDATE service_messages SET read_agent=1 WHERE thread_id=? AND sender='user'`, threadID)
	_, _ = s.Store.DB.Exec(`UPDATE service_threads SET unread_agent=0, read_agent_upto=? WHERE id=?`, upto, threadID)

	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

func (s *Server) adminServiceReply(w http.ResponseWriter, r *http.Request) {
	var in struct {
		ThreadID int64  `json:"thread_id"`
		Body     string `json:"body"`
	}
	if !svcDecode(w, r, &in) {
		return
	}
	body, ok := svcCheckBody(w, in.Body)
	if !ok {
		return
	}
	t := nowISO()

	tx, err := s.Store.DB.Begin()
	if err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	defer tx.Rollback()
	var one int
	if err := tx.QueryRow(`SELECT 1 FROM service_threads WHERE id = ?`, in.ThreadID).Scan(&one); err != nil {
		if errors.Is(err, sql.ErrNoRows) {
			fail(w, http.StatusNotFound, "会话不存在")
			return
		}
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if _, err := svcInsertMessage(tx, in.ThreadID, "agent", body, "text", "", t); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if _, err := tx.Exec(
		`UPDATE service_threads SET last_message=?, unread_user=unread_user+1, updated_at=?, auto_replied_at=0 WHERE id=?`,
		svcTrunc(body, 80), t, in.ThreadID,
	); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	if err := tx.Commit(); err != nil {
		fail(w, http.StatusInternalServerError, "发送失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// ------------------------------------------------------------------ 归档（每 6 小时把超出 KEEP 条的旧消息加密传对象存储）

type svcArchiveCfg struct {
	endpoint, bucket, region, key, secret, prefix, publicBase string
}

// svcEnvFile 读 console 的 .env 当环境变量的兜底，等价 Python 的 _archive_settings。
func svcEnvFile() map[string]string {
	path := os.Getenv("CHAT_S3_ENV")
	if path == "" {
		path = "/opt/xiaoyu-console/.env"
	}
	out := map[string]string{}
	data, err := os.ReadFile(path)
	if err != nil {
		return out
	}
	for _, line := range strings.Split(string(data), "\n") {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		k, v, ok := strings.Cut(line, "=")
		if !ok {
			continue
		}
		out[strings.TrimSpace(k)] = strings.Trim(strings.TrimSpace(v), `"'`)
	}
	return out
}

func svcPick(file map[string]string, key, def string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	if v := file[key]; v != "" {
		return v
	}
	return def
}

func svcArchiveConfig() svcArchiveCfg {
	f := svcEnvFile()
	prefix := svcPick(f, "S3_PREFIX", "")
	if prefix == "" {
		prefix = svcPick(f, "CHAT_S3_PREFIX", "xiaoyu/chat")
	}
	return svcArchiveCfg{
		endpoint:   svcPick(f, "S3_ENDPOINT", "https://cn-nb2.rains3.com"),
		bucket:     svcPick(f, "S3_BUCKET", "11123"),
		region:     svcPick(f, "S3_REGION", "cn-nb2"),
		key:        svcPick(f, "S3_KEY", ""),
		secret:     svcPick(f, "S3_SECRET", ""),
		prefix:     strings.Trim(prefix, "/"),
		publicBase: strings.TrimRight(svcPick(f, "PUBLIC_BASE", "https://11123.cn-nb2.rains3.com"), "/"),
	}
}

func svcArchiveKeep() int {
	n, err := strconv.Atoi(os.Getenv("CHAT_ARCHIVE_KEEP"))
	if err != nil || n < 50 {
		return 300
	}
	return n
}

var (
	svcS3Once sync.Once
	svcS3Cli  *s3.Client
)

func svcS3Client(cfg svcArchiveCfg) *s3.Client {
	if cfg.key == "" || cfg.secret == "" {
		return nil
	}
	svcS3Once.Do(func() {
		svcS3Cli = s3.New(s3.Options{
			Region:       cfg.region,
			BaseEndpoint: aws.String(cfg.endpoint),
			Credentials:  credentials.NewStaticCredentialsProvider(cfg.key, cfg.secret, ""),
		})
	})
	return svcS3Cli
}

// svcArchiveKey 用和 Python 一样的派生方式：sha256("chat-archive:" + meta.secret)。
func (s *Server) svcArchiveKey() []byte {
	var secret string
	_ = s.Store.DB.QueryRow(`SELECT v FROM meta WHERE k='secret'`).Scan(&secret)
	sum := sha256.Sum256([]byte("chat-archive:" + secret))
	return sum[:]
}

// shortcut: 归档密文是 AES-GCM（nonce||ciphertext），不是 Fernet 格式，
// 与 Python 版 cryptography.fernet 不兼容；要读迁移前的历史归档只能用 Python 版。
// 需要双向兼容时再换成 Fernet 编码。
func svcSeal(key, plain []byte) ([]byte, error) {
	block, err := aes.NewCipher(key)
	if err != nil {
		return nil, err
	}
	gcm, err := cipher.NewGCM(block)
	if err != nil {
		return nil, err
	}
	nonce := make([]byte, gcm.NonceSize())
	if _, err := io.ReadFull(rand.Reader, nonce); err != nil {
		return nil, err
	}
	return gcm.Seal(nonce, nonce, plain, nil), nil
}

func (s *Server) serviceArchiveLoop() {
	time.Sleep(15 * time.Second)
	for {
		s.serviceArchiveOnce()
		time.Sleep(6 * time.Hour)
	}
}

func (s *Server) serviceArchiveOnce() {
	cfg := svcArchiveConfig()
	cli := svcS3Client(cfg)
	if cli == nil {
		return
	}
	key := s.svcArchiveKey()

	rows, err := s.Store.DB.Query(`SELECT id FROM service_threads`)
	if err != nil {
		log.Printf("[chat-archive] %v", err)
		return
	}
	var ids []int64
	for rows.Next() {
		var id int64
		if rows.Scan(&id) == nil {
			ids = append(ids, id)
		}
	}
	rows.Close()
	for _, tid := range ids {
		if err := s.svcArchiveThread(cli, cfg, key, tid); err != nil {
			log.Printf("[chat-archive] thread %d: %v", tid, err)
		}
	}
}

func (s *Server) svcArchiveThread(cli *s3.Client, cfg svcArchiveCfg, key []byte, tid int64) error {
	rows, err := s.Store.DB.Query(
		`SELECT id, sender, body, kind, media_url, read_user, read_agent, created_at FROM service_messages
		 WHERE thread_id = ? ORDER BY id DESC LIMIT -1 OFFSET ?`,
		tid, svcArchiveKeep(),
	)
	if err != nil {
		return err
	}
	type msg struct {
		ID        int64  `json:"id"`
		Sender    string `json:"sender"`
		Body      string `json:"body"`
		Kind      string `json:"kind"`
		MediaURL  string `json:"media_url"`
		ReadUser  int    `json:"read_user"`
		ReadAgent int    `json:"read_agent"`
		CreatedAt string `json:"created_at"`
	}
	var msgs []msg
	for rows.Next() {
		var m msg
		if err := rows.Scan(&m.ID, &m.Sender, &m.Body, &m.Kind, &m.MediaURL, &m.ReadUser, &m.ReadAgent, &m.CreatedAt); err != nil {
			rows.Close()
			return err
		}
		msgs = append(msgs, m)
	}
	rows.Close()
	if err := rows.Err(); err != nil {
		return err
	}
	if len(msgs) == 0 {
		return nil
	}
	for i, j := 0, len(msgs)-1; i < j; i, j = i+1, j-1 {
		msgs[i], msgs[j] = msgs[j], msgs[i]
	}

	var buf bytes.Buffer
	enc := json.NewEncoder(&buf)
	enc.SetEscapeHTML(false)
	for _, m := range msgs {
		if err := enc.Encode(m); err != nil {
			return err
		}
	}
	payload := bytes.TrimSuffix(buf.Bytes(), []byte("\n"))
	sealed, err := svcSeal(key, payload)
	if err != nil {
		return err
	}

	fromID, toID := msgs[0].ID, msgs[len(msgs)-1].ID
	objKey := fmt.Sprintf("%s/%d/%d-%d.jsonl.enc", cfg.prefix, tid, fromID, toID)
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Minute)
	defer cancel()
	if _, err := cli.PutObject(ctx, &s3.PutObjectInput{
		Bucket:      aws.String(cfg.bucket),
		Key:         aws.String(objKey),
		Body:        bytes.NewReader(sealed),
		ContentType: aws.String("application/octet-stream"),
	}); err != nil {
		return err
	}

	// 上传成功后再删数据库里的旧消息，避免传输失败丢聊天记录。
	tx, err := s.Store.DB.Begin()
	if err != nil {
		return err
	}
	defer tx.Rollback()
	if _, err := tx.Exec(
		`INSERT INTO service_archives(thread_id, s3_key, from_id, to_id, count, created_at)
		 VALUES (?,?,?,?,?,?)`,
		tid, objKey, fromID, toID, len(msgs), nowISO(),
	); err != nil {
		return err
	}
	for _, m := range msgs {
		if _, err := tx.Exec(`DELETE FROM service_messages WHERE id = ?`, m.ID); err != nil {
			return err
		}
	}
	return tx.Commit()
}
