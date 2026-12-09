package api

import (
	"net/http"
	"strings"
	"time"
)

// adminLogin 行为与 Python 一致：密码 trim 后恒定时间比较，签发 7 天 sid。
func (s *Server) adminLogin(w http.ResponseWriter, r *http.Request) {
	var in struct {
		Password string `json:"password"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	if s.AdminPass == "" {
		fail(w, http.StatusServiceUnavailable, "服务端未配置 ADMIN_PASSWORD")
		return
	}
	if !constTimeEqual(strings.TrimSpace(in.Password), s.AdminPass) {
		fail(w, http.StatusForbidden, "密码不对")
		return
	}
	token, err := newSessionToken()
	if err != nil {
		fail(w, http.StatusInternalServerError, "登录失败")
		return
	}
	created := time.Now().Unix()
	expires := created + sessionDays*86400
	if _, err := s.Store.DB.Exec(
		`INSERT INTO sessions(token, created_at, expires_at) VALUES (?,?,?)`, token, created, expires,
	); err != nil {
		fail(w, http.StatusInternalServerError, "登录失败")
		return
	}
	_, _ = s.Store.DB.Exec(`DELETE FROM sessions WHERE expires_at < ?`, created)
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    token,
		Path:     "/",
		MaxAge:   sessionDays * 86400,
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
	})
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "expires_at": expires})
}

func (s *Server) adminLogout(w http.ResponseWriter, r *http.Request) {
	if c, err := r.Cookie(cookieName); err == nil && c.Value != "" {
		_, _ = s.Store.DB.Exec(`DELETE FROM sessions WHERE token=?`, c.Value)
	}
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    "",
		Path:     "/",
		MaxAge:   -1,
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
	})
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminMe(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

type recentFeedback struct {
	ID        int64  `json:"id"`
	Category  string `json:"category"`
	Content   string `json:"content"`
	Status    string `json:"status"`
	CreatedAt string `json:"created_at"`
}

func (s *Server) adminStats(w http.ResponseWriter, r *http.Request) {
	db := s.Store.DB
	count := func(q string) int {
		var n int
		if err := db.QueryRow(q).Scan(&n); err != nil {
			return 0 // service_threads 由客服模块建表，未整合时视为 0
		}
		return n
	}
	recent := []recentFeedback{}
	rows, err := db.Query(
		`SELECT id, category, content, status, created_at FROM feedback ORDER BY id DESC LIMIT 5`)
	if err == nil {
		for rows.Next() {
			var f recentFeedback
			if rows.Scan(&f.ID, &f.Category, &f.Content, &f.Status, &f.CreatedAt) == nil {
				recent = append(recent, f)
			}
		}
		rows.Close()
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"announcements":   count(`SELECT COUNT(*) FROM announcements`),
		"feedback_open":   count(`SELECT COUNT(*) FROM feedback WHERE status='open'`),
		"feedback_total":  count(`SELECT COUNT(*) FROM feedback`),
		"chat_threads":    count(`SELECT COUNT(*) FROM service_threads`),
		"chat_unread":     count(`SELECT COALESCE(SUM(unread_agent),0) FROM service_threads`),
		"users":           count(`SELECT COUNT(*) FROM users`),
		"start_modules":   count(`SELECT COUNT(*) FROM start_modules`),
		"recent_feedback": recent,
	})
}
