package console

import (
	"crypto/hmac"
	"crypto/rand"
	"encoding/base64"
	"encoding/json"
	"net/http"
	"strings"
	"sync"
	"time"
)

// sessionStore 会话只在内存里，进程重启后需要重新登录（与 Python 版一致）。
type sessionStore struct {
	mu sync.Mutex
	m  map[string]time.Time
}

func newSessionStore() *sessionStore {
	return &sessionStore{m: map[string]time.Time{}}
}

func (s *sessionStore) set(token string, exp time.Time) {
	s.mu.Lock()
	s.m[token] = exp
	s.mu.Unlock()
}

func (s *sessionStore) valid(token string) bool {
	s.mu.Lock()
	exp, ok := s.m[token]
	s.mu.Unlock()
	return ok && exp.After(time.Now())
}

func (s *sessionStore) del(token string) {
	s.mu.Lock()
	delete(s.m, token)
	s.mu.Unlock()
}

type loginIn struct {
	Username string `json:"username"`
	Password string `json:"password"`
}

// login 控制台自己的账号：CONSOLE_USER / CONSOLE_PASS，不碰 8080 的管理员密码。
func (s *Server) login(w http.ResponseWriter, r *http.Request) {
	if s.cfg.ConsolePass == "" {
		fail(w, http.StatusInternalServerError, "服务端未配置 CONSOLE_PASS")
		return
	}
	var in loginIn
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<10)).Decode(&in); err != nil {
		fail(w, http.StatusBadRequest, "请求体不是合法 JSON")
		return
	}
	// 前端登录页只收密码，所以用户名留空时按 CONSOLE_USER 处理；带上用户名就必须对得上。
	userOK := in.Username == "" || strings.TrimSpace(in.Username) == s.cfg.ConsoleUser
	passOK := hmac.Equal([]byte(in.Password), []byte(s.cfg.ConsolePass))
	if !userOK || !passOK {
		fail(w, http.StatusUnauthorized, "用户名或密码不对")
		return
	}
	token := randToken()
	s.sess.set(token, time.Now().Add(sessionTTL))
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    token,
		Path:     "/",
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
		MaxAge:   int(sessionTTL.Seconds()),
	})
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) logout(w http.ResponseWriter, r *http.Request) {
	if c, err := r.Cookie(cookieName); err == nil {
		s.sess.del(c.Value)
	}
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    "",
		Path:     "/",
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
		MaxAge:   -1,
	})
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// admin 是认证中间件：没登录就 401，前端 api() 收到 401 会跳登录页。
func (s *Server) admin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		c, err := r.Cookie(cookieName)
		if err != nil || !s.sess.valid(c.Value) {
			fail(w, http.StatusUnauthorized, "未登录或登录已过期")
			return
		}
		next(w, r)
	}
}

// randToken 对应 secrets.token_urlsafe(24)。
func randToken() string {
	b := make([]byte, 24)
	if _, err := rand.Read(b); err != nil {
		panic(err) // 熵源坏了没法继续服务
	}
	return base64.RawURLEncoding.EncodeToString(b)
}
