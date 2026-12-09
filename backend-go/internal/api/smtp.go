package api

import (
	"fmt"
	"net/http"
	"strconv"
	"strings"
)

// 发信实现 sendMailErr 放在 users.go（与验证码登录共用）；这里只做后台 SMTP 配置接口。

func (s *Server) setSetting(key, value string) error {
	_, err := s.Store.DB.Exec(
		`INSERT INTO settings(key, value) VALUES(?, ?)
		 ON CONFLICT(key) DO UPDATE SET value = excluded.value`, key, value)
	return err
}

func (s *Server) setMailErr(msg string) {
	s.mailMu.Lock()
	s.lastMailErr = msg
	s.mailMu.Unlock()
}

func (s *Server) getMailErr() string {
	s.mailMu.Lock()
	defer s.mailMu.Unlock()
	return s.lastMailErr
}

func (s *Server) adminGetSMTP(w http.ResponseWriter, r *http.Request) {
	user, pass, host, port := s.smtpCreds()
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":         true,
		"user":       user,
		"host":       host,
		"port":       port,
		"configured": user != "" && pass != "",
	})
}

func (s *Server) adminSetSMTP(w http.ResponseWriter, r *http.Request) {
	var in struct {
		User string  `json:"user"`
		Pass string  `json:"pass"`
		Host string  `json:"host"`
		Port float64 `json:"port"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	user := strings.TrimSpace(in.User)
	pass := strings.TrimSpace(in.Pass)
	host := strings.TrimSpace(in.Host)
	if host == "" {
		host = "smtp.qq.com"
	}
	port := int(in.Port)
	if port <= 0 {
		port = 465
	}
	for k, v := range map[string]string{
		"smtp_user": user,
		"smtp_host": host,
		"smtp_port": strconv.Itoa(port),
	} {
		if err := s.setSetting(k, v); err != nil {
			fail(w, http.StatusInternalServerError, "保存失败")
			return
		}
	}
	if pass != "" {
		if err := s.setSetting("smtp_pass", pass); err != nil {
			fail(w, http.StatusInternalServerError, "保存失败")
			return
		}
	}
	configured := user != "" && (pass != "" || s.setting("smtp_pass", "") != "")
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "configured": configured})
}

func (s *Server) adminTestSMTP(w http.ResponseWriter, r *http.Request) {
	var in struct {
		To string `json:"to"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	to := strings.ToLower(strings.TrimSpace(in.To))
	if to == "" {
		fail(w, http.StatusBadRequest, "填一个收件邮箱")
		return
	}
	if err := s.sendMailErr(to, "888888"); err != nil {
		detail := fmt.Sprintf("%T: %v", err, err)
		s.setMailErr(detail)
		writeJSON(w, http.StatusOK, map[string]any{"ok": false, "sent": false, "detail": "发送失败：" + detail})
		return
	}
	s.setMailErr("")
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "sent": true, "detail": "已发送"})
}
