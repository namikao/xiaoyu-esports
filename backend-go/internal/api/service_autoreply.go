package api

import (
	"database/sql"
	"errors"
	"log"
	"strconv"
	"strings"
	"time"
)

// 客服自动回复：客服离线（或久未回复）时回一条后台可配的提示。
// 配置在 app_config，控制台「App 配置」页可改；键缺失时才用这里的默认值。
const (
	svcAutoReplyDefaultText = "如果有急事的话，先进售后群"
	svcAutoReplyDedupSec    = 6 * 3600 // 同会话 6 小时内只自动回一次
)

type svcAutoReplyCfg struct {
	Enabled     bool
	WhenOffline bool
	Delay       time.Duration
	Text        string
}

func (s *Server) svcAutoReplyConfig() svcAutoReplyCfg {
	cfg := svcAutoReplyCfg{
		Enabled:     true,
		WhenOffline: true,
		Delay:       5 * time.Minute,
		Text:        svcAutoReplyDefaultText,
	}
	kv, err := s.appConfig()
	if err != nil {
		return cfg
	}
	cfg.Enabled = svcCfgOn(kv["service_auto_reply_enabled"], true)
	cfg.WhenOffline = svcCfgOn(kv["service_auto_reply_when_offline"], true)
	if n, err := strconv.Atoi(strings.TrimSpace(kv["service_auto_reply_delay_min"])); err == nil && n >= 0 {
		cfg.Delay = time.Duration(n) * time.Minute
	}
	if text := strings.TrimSpace(kv["service_auto_reply_text"]); text != "" {
		cfg.Text = text
	}
	return cfg
}

// svcCfgOn 解析开关型配置：空/缺失用默认，其余按常见真值判断。
func svcCfgOn(v string, def bool) bool {
	switch strings.ToLower(strings.TrimSpace(v)) {
	case "":
		return def
	case "1", "true", "yes", "on":
		return true
	}
	return false
}

// svcAutoReply 在会话最后一条消息是用户发的、且已过去 minAge 时写一条自动回复。
// 返回是否真的写了（6 小时去重、客服已经回过、后台已关都返回 false）。
func (s *Server) svcAutoReply(threadID int64, cfg svcAutoReplyCfg, minAge time.Duration) bool {
	if !cfg.Enabled || cfg.Text == "" {
		return false
	}
	tx, err := s.Store.DB.Begin()
	if err != nil {
		log.Printf("[auto-reply] thread %d: %v", threadID, err)
		return false
	}
	defer tx.Rollback()

	var lastAt int64
	if err := tx.QueryRow(`SELECT auto_replied_at FROM service_threads WHERE id = ?`, threadID).Scan(&lastAt); err != nil {
		if !errors.Is(err, sql.ErrNoRows) {
			log.Printf("[auto-reply] thread %d: %v", threadID, err)
		}
		return false
	}
	now := time.Now().Unix()
	// 客服已经回复过（最后一条不是用户消息）就不自动回，避免抢话。
	var sender, created string
	if err := tx.QueryRow(
		`SELECT sender, created_at FROM service_messages WHERE thread_id = ? ORDER BY id DESC LIMIT 1`, threadID,
	).Scan(&sender, &created); err != nil {
		if !errors.Is(err, sql.ErrNoRows) {
			log.Printf("[auto-reply] thread %d: %v", threadID, err)
		}
		return false
	}
	if sender != "user" {
		return false
	}
	sent, err := time.ParseInLocation("2006-01-02 15:04:05", created, cnTZ)
	if err != nil || time.Since(sent) < minAge {
		return false
	}
	if lastAt > 0 && now-lastAt < svcAutoReplyDedupSec {
		return false
	}

	t := nowISO()
	if _, err := svcInsertMessage(tx, threadID, "agent", cfg.Text, "auto", "", t); err != nil {
		log.Printf("[auto-reply] thread %d: %v", threadID, err)
		return false
	}
	if _, err := tx.Exec(
		`UPDATE service_threads SET last_message=?, unread_user=unread_user+1, updated_at=?, auto_replied_at=? WHERE id=?`,
		svcTrunc(cfg.Text, 80), t, now, threadID,
	); err != nil {
		log.Printf("[auto-reply] thread %d: %v", threadID, err)
		return false
	}
	if err := tx.Commit(); err != nil {
		log.Printf("[auto-reply] thread %d: %v", threadID, err)
		return false
	}
	return true
}

// serviceAutoReplyLoop 每 30 秒扫一次：有用户消息躺着超过 delay 且客服没回，就自动回一条。
func (s *Server) serviceAutoReplyLoop() {
	time.Sleep(20 * time.Second) // 等建表和启动完成
	for {
		s.serviceAutoReplyOnce()
		time.Sleep(30 * time.Second)
	}
}

func (s *Server) serviceAutoReplyOnce() {
	cfg := s.svcAutoReplyConfig()
	if !cfg.Enabled {
		return
	}
	rows, err := s.Store.DB.Query(`SELECT id FROM service_threads WHERE unread_agent > 0`)
	if err != nil {
		log.Printf("[auto-reply] scan: %v", err)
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
	for _, id := range ids {
		s.svcAutoReply(id, cfg, cfg.Delay)
	}
}
