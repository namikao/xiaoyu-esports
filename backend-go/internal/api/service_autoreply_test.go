package api

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

// 自动回复测试：用户发消息 → 客服离线/久未回时写一条 agent 消息。

func newAutoReplyEnv(t *testing.T, agentLastSeenAt int64) (s *Server, agentID int64, clientToken string) {
	t.Helper()
	s = newTestServer(t)
	if err := s.initServiceTables(); err != nil {
		t.Fatalf("init service tables: %v", err)
	}
	clientID := autoReplyUser(t, s, "10001@qq.com", 0)
	agentID = autoReplyUser(t, s, "10002@qq.com", agentLastSeenAt)
	if _, err := s.Store.DB.Exec(
		`INSERT INTO service_agents(user_id, sort_order, online, created_at) VALUES (?,0,1,?)`, agentID, nowISO(),
	); err != nil {
		t.Fatalf("insert agent: %v", err)
	}
	clientToken = fmt.Sprintf("tok-%d", clientID)
	if _, err := s.Store.DB.Exec(
		`INSERT INTO user_tokens(token, user_id, created_at) VALUES (?,?,?)`, clientToken, clientID, nowISO(),
	); err != nil {
		t.Fatalf("insert token: %v", err)
	}
	return s, agentID, clientToken
}

func autoReplyUser(t *testing.T, s *Server, email string, lastSeenAt int64) int64 {
	t.Helper()
	res, err := s.Store.DB.Exec(
		`INSERT INTO users(email, nick, pwd_hash, last_seen, last_seen_at, created_at) VALUES (?,?,?,?,?,?)`,
		email, "u", "x", "", lastSeenAt, nowISO(),
	)
	if err != nil {
		t.Fatalf("insert user %s: %v", email, err)
	}
	id, err := res.LastInsertId()
	if err != nil {
		t.Fatalf("user id: %v", err)
	}
	return id
}

func autoReplySetConfig(t *testing.T, s *Server, kv map[string]string) {
	t.Helper()
	for k, v := range kv {
		if _, err := s.Store.DB.Exec(
			`INSERT INTO app_config(k, v, updated_at) VALUES (?,?,?)
			 ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at`, k, v, nowISO(),
		); err != nil {
			t.Fatalf("set config %s: %v", k, err)
		}
	}
}

func autoReplySend(t *testing.T, s *Server, token string, agentID int64, body string) int64 {
	t.Helper()
	req := httptest.NewRequest(http.MethodPost, "/api/v1/service/chat",
		strings.NewReader(fmt.Sprintf(`{"agent_id":%d,"body":%q}`, agentID, body)))
	req.Header.Set("Authorization", "Bearer "+token)
	rec := httptest.NewRecorder()
	s.serviceSend(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("send: %d %s", rec.Code, rec.Body.String())
	}
	var out struct {
		ThreadID int64 `json:"thread_id"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &out); err != nil {
		t.Fatalf("send decode: %v", err)
	}
	return out.ThreadID
}

func autoReplyMsgs(t *testing.T, s *Server, threadID int64) []string {
	t.Helper()
	rows, err := s.Store.DB.Query(
		`SELECT body FROM service_messages WHERE thread_id=? AND sender='agent' AND kind='auto' ORDER BY id`, threadID,
	)
	if err != nil {
		t.Fatalf("query auto msgs: %v", err)
	}
	defer rows.Close()
	var out []string
	for rows.Next() {
		var b string
		if err := rows.Scan(&b); err != nil {
			t.Fatalf("scan: %v", err)
		}
		out = append(out, b)
	}
	return out
}

func autoReplyAgentToken(t *testing.T, s *Server, agentID int64) string {
	t.Helper()
	token := fmt.Sprintf("tok-agent-%d", agentID)
	if _, err := s.Store.DB.Exec(
		`INSERT INTO user_tokens(token, user_id, created_at) VALUES (?,?,?)`, token, agentID, nowISO(),
	); err != nil {
		t.Fatalf("agent token: %v", err)
	}
	return token
}

func autoReplyThreadAt(t *testing.T, s *Server, threadID int64) int64 {
	t.Helper()
	var at int64
	if err := s.Store.DB.QueryRow(`SELECT auto_replied_at FROM service_threads WHERE id=?`, threadID).Scan(&at); err != nil {
		t.Fatalf("thread auto_replied_at: %v", err)
	}
	return at
}

// 把会话最后一条用户消息的时间改到 at，模拟消息到达时间，避免测试卡在秒边界上。
func autoReplyStampLastUser(t *testing.T, s *Server, threadID int64, at time.Time) {
	t.Helper()
	var msgID int64
	if err := s.Store.DB.QueryRow(
		`SELECT id FROM service_messages WHERE thread_id=? AND sender='user' ORDER BY id DESC LIMIT 1`, threadID,
	).Scan(&msgID); err != nil {
		t.Fatalf("last user msg: %v", err)
	}
	if _, err := s.Store.DB.Exec(
		`UPDATE service_messages SET created_at=? WHERE id=?`, at.In(cnTZ).Format("2006-01-02 15:04:05"), msgID,
	); err != nil {
		t.Fatalf("stamp last user msg: %v", err)
	}
}

func TestServiceAutoReplyOfflineImmediateNoRepeat(t *testing.T) {
	s, agentID, clientToken := newAutoReplyEnv(t, 0) // 客服从没心跳 → 离线

	threadID := autoReplySend(t, s, clientToken, agentID, "在吗")
	msgs := autoReplyMsgs(t, s, threadID)
	if len(msgs) != 1 || msgs[0] != svcAutoReplyDefaultText {
		t.Fatalf("离线应立即回一次默认文案，got %v", msgs)
	}
	if at := autoReplyThreadAt(t, s, threadID); at == 0 {
		t.Fatal("auto_replied_at 没写")
	}
	var unreadUser int
	_ = s.Store.DB.QueryRow(`SELECT unread_user FROM service_threads WHERE id=?`, threadID).Scan(&unreadUser)
	if unreadUser != 1 {
		t.Fatalf("unread_user = %d, want 1", unreadUser)
	}

	// 同一条用户消息不会重复回（客户端重试也算）。
	if s.svcAutoReply(threadID, s.svcAutoReplyConfig(), 0) {
		t.Fatal("同一条用户消息被重复自动回复")
	}

	// 上一条已回、用户又发了更新的消息 → 立即再回一条。
	if _, err := s.Store.DB.Exec(
		`UPDATE service_threads SET auto_replied_at=? WHERE id=?`, time.Now().Add(-10*time.Second).Unix(), threadID,
	); err != nil {
		t.Fatalf("rewind auto_replied_at: %v", err)
	}
	autoReplySend(t, s, clientToken, agentID, "还在吗")
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 2 {
		t.Fatalf("新消息应再立即回一条，got %d 条", len(msgs))
	}

	// 客服真实回复后 auto_replied_at 归零，下一条用户消息可以再触发。
	agentToken := autoReplyAgentToken(t, s, agentID)
	req := httptest.NewRequest(http.MethodPost, "/api/v1/service/inbox/reply",
		strings.NewReader(fmt.Sprintf(`{"thread_id":%d,"body":"在的"}`, threadID)))
	req.Header.Set("Authorization", "Bearer "+agentToken)
	rec := httptest.NewRecorder()
	s.serviceInboxReply(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("agent reply: %d %s", rec.Code, rec.Body.String())
	}
	if at := autoReplyThreadAt(t, s, threadID); at != 0 {
		t.Fatalf("真实回复后 auto_replied_at = %d, want 0", at)
	}

	autoReplySend(t, s, clientToken, agentID, "人呢")
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 3 {
		t.Fatalf("真实回复后应能再次自动回复，got %d 条", len(msgs))
	}
}

func TestServiceAutoReplyDelayWhileOnline(t *testing.T) {
	s, agentID, clientToken := newAutoReplyEnv(t, time.Now().Unix()) // 客服在线
	autoReplySetConfig(t, s, map[string]string{
		"service_auto_reply_when_offline": "0",
		"service_auto_reply_delay_min":    "5",
	})

	threadID := autoReplySend(t, s, clientToken, agentID, "忙吗")
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 0 {
		t.Fatalf("在线时不应立即回，got %v", msgs)
	}
	s.serviceAutoReplyOnce() // 消息才刚发，不到 5 分钟
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 0 {
		t.Fatalf("未到延迟就回了：%v", msgs)
	}

	// delay=0：下一轮扫描就该回，且只回一次。
	autoReplySetConfig(t, s, map[string]string{"service_auto_reply_delay_min": "0"})
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 1 {
		t.Fatalf("delay=0 应回一条，got %v", msgs)
	}
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 1 {
		t.Fatalf("扫描重复触发，got %v", msgs)
	}
}

// 客服打开会话读过但没回（unread_agent 已清零）也必须能触发，这是真实缺口场景。
func TestServiceAutoReplyAfterAgentReadWithoutReply(t *testing.T) {
	s, agentID, clientToken := newAutoReplyEnv(t, time.Now().Unix()) // 客服在线，走延迟分支
	autoReplySetConfig(t, s, map[string]string{
		"service_auto_reply_when_offline": "0",
		"service_auto_reply_delay_min":    "0",
	})

	threadID := autoReplySend(t, s, clientToken, agentID, "客服在吗")
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 0 {
		t.Fatalf("在线时不应立即回，got %v", msgs)
	}

	// 客服打开会话读了一遍，unread_agent 清零，但没有回复。
	agentToken := autoReplyAgentToken(t, s, agentID)
	req := httptest.NewRequest(http.MethodGet, fmt.Sprintf("/api/v1/service/inbox/messages?thread_id=%d", threadID), nil)
	req.Header.Set("Authorization", "Bearer "+agentToken)
	rec := httptest.NewRecorder()
	s.serviceInboxMessages(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("inbox messages: %d %s", rec.Code, rec.Body.String())
	}
	var unread int
	if err := s.Store.DB.QueryRow(`SELECT unread_agent FROM service_threads WHERE id=?`, threadID).Scan(&unread); err != nil {
		t.Fatalf("unread_agent: %v", err)
	}
	if unread != 0 {
		t.Fatalf("unread_agent = %d, want 0（已读未回）", unread)
	}

	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 1 {
		t.Fatalf("已读未回且超过延迟应自动回一次，got %v", msgs)
	}
}

func TestServiceAutoReplyDisabledAndCustomText(t *testing.T) {
	s, agentID, clientToken := newAutoReplyEnv(t, 0)
	autoReplySetConfig(t, s, map[string]string{"service_auto_reply_enabled": "0"})

	threadID := autoReplySend(t, s, clientToken, agentID, "有人吗")
	autoReplySetConfig(t, s, map[string]string{"service_auto_reply_delay_min": "0"})
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 0 {
		t.Fatalf("关掉开关还回了：%v", msgs)
	}

	// 打开并换文案：立即回配置里的文案。
	autoReplySetConfig(t, s, map[string]string{
		"service_auto_reply_enabled": "1",
		"service_auto_reply_text":    "客服暂时不在，进群找人",
	})
	autoReplySend(t, s, clientToken, agentID, "再问一次")
	msgs := autoReplyMsgs(t, s, threadID)
	if len(msgs) != 1 || msgs[0] != "客服暂时不在，进群找人" {
		t.Fatalf("自定义文案没生效，got %v", msgs)
	}
}

// 核心回归：延迟 0、客服不回时，用户每批新消息都能拿到一条自动回复，
// 不会被"同会话只回一次"锁死；客服真实回复后仍按新消息回。
func TestServiceAutoReplyPerNewUserMessage(t *testing.T) {
	s, agentID, clientToken := newAutoReplyEnv(t, time.Now().Unix()) // 客服在线 → 只走后台扫描
	autoReplySetConfig(t, s, map[string]string{
		"service_auto_reply_when_offline": "0",
		"service_auto_reply_delay_min":    "0",
	})

	base := time.Now().Add(-time.Minute)
	threadID := autoReplySend(t, s, clientToken, agentID, "一条")
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 0 {
		t.Fatalf("在线时不应立即回，got %v", msgs)
	}

	// 用户连发 3 条（同一批到达）：只应得到 1 条自动回复。
	autoReplySend(t, s, clientToken, agentID, "二条")
	autoReplySend(t, s, clientToken, agentID, "三条")
	autoReplyStampLastUser(t, s, threadID, base)
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 1 {
		t.Fatalf("连发 3 条应只回 1 条，got %d 条", len(msgs))
	}
	if at := autoReplyThreadAt(t, s, threadID); at != base.Unix() {
		t.Fatalf("auto_replied_at = %d, want 最后一条用户消息 %d", at, base.Unix())
	}
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 1 {
		t.Fatalf("同一批消息被重复自动回复，got %d 条", len(msgs))
	}

	// 过了一会用户再发第 4 条：又是 1 条（共 2 条），不被去重锁死。
	autoReplySend(t, s, clientToken, agentID, "四条")
	autoReplyStampLastUser(t, s, threadID, base.Add(30*time.Second))
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 2 {
		t.Fatalf("新消息应再回 1 条（共 2 条），got %d 条", len(msgs))
	}

	// 客服真实回复：不重复自动回。
	agentToken := autoReplyAgentToken(t, s, agentID)
	req := httptest.NewRequest(http.MethodPost, "/api/v1/service/inbox/reply",
		strings.NewReader(fmt.Sprintf(`{"thread_id":%d,"body":"在的"}`, threadID)))
	req.Header.Set("Authorization", "Bearer "+agentToken)
	rec := httptest.NewRecorder()
	s.serviceInboxReply(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("agent reply: %d %s", rec.Code, rec.Body.String())
	}
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 2 {
		t.Fatalf("客服回复后不应再自动回，got %d 条", len(msgs))
	}

	// 客服回复后用户再发：仍按新消息回一次（共 3 条）。
	autoReplySend(t, s, clientToken, agentID, "五条")
	autoReplyStampLastUser(t, s, threadID, base.Add(60*time.Second))
	s.serviceAutoReplyOnce()
	if msgs := autoReplyMsgs(t, s, threadID); len(msgs) != 3 {
		t.Fatalf("客服回复后新消息应回 1 条（共 3 条），got %d 条", len(msgs))
	}
}
