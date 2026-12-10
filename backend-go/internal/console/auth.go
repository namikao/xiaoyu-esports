package console

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/json"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"
)

// sessionStore 用无状态签名 token 记会话，进程重启后旧 cookie 依然有效。
// token = base64url(exp) + "." + base64url(HMAC-SHA256(secret, "admin|"+exp+"|"+ver))。
// 控制台只有一个账号，token 里不带用户名；ver 来自库里的 console_sess_ver，
// 改密码时换一个，所有旧 cookie 立即失效。
type sessionStore struct {
	secret []byte
	ttl    time.Duration

	// dead 是 logout 掉 token 的黑名单，重启丢失可接受（cookie 已清，下次登录即新 token）。
	mu   sync.Mutex
	dead map[string]time.Time
}

func newSessionStore(secret []byte, ttl time.Duration) *sessionStore {
	return &sessionStore{secret: secret, ttl: ttl, dead: map[string]time.Time{}}
}

// sessionSecret 优先 CONSOLE_SECRET，其次 env CONSOLE_PASS，最后库里已保存的密码 hash
// （部署 env 一般一直在，所以重启后密钥不变；env 去掉后旧会话失效一次，之后靠库里 hash 稳定）。
// 都没配时登录本来就不通，用随机 secret 兜底，避免可伪造。
func sessionSecret(cfg Config, passHash string) []byte {
	if cfg.ConsoleSecret != "" {
		return []byte(cfg.ConsoleSecret)
	}
	material := cfg.ConsolePass
	if material == "" {
		material = passHash
	}
	if material != "" {
		sum := sha256.Sum256([]byte("openchamber-console|" + material))
		return sum[:]
	}
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		panic(err) // 熵源坏了没法继续服务
	}
	return b
}

func (s *sessionStore) mac(payload string) []byte {
	m := hmac.New(sha256.New, s.secret)
	m.Write([]byte(payload))
	return m.Sum(nil)
}

func (s *sessionStore) issue(now time.Time, ver string) string {
	exp := strconv.FormatInt(now.Add(s.ttl).Unix(), 10)
	sig := s.mac("admin|" + exp + "|" + ver)
	return base64.RawURLEncoding.EncodeToString([]byte(exp)) + "." +
		base64.RawURLEncoding.EncodeToString(sig)
}

// expOf 解出 token 的过期时间；签名（含 ver）不对返回 false。
func (s *sessionStore) expOf(token, ver string) (int64, bool) {
	a, b, ok := strings.Cut(token, ".")
	if !ok {
		return 0, false
	}
	rawExp, err := base64.RawURLEncoding.DecodeString(a)
	if err != nil {
		return 0, false
	}
	sig, err := base64.RawURLEncoding.DecodeString(b)
	if err != nil {
		return 0, false
	}
	expStr := string(rawExp)
	if !hmac.Equal(sig, s.mac("admin|"+expStr+"|"+ver)) {
		return 0, false
	}
	exp, err := strconv.ParseInt(expStr, 10, 64)
	if err != nil {
		return 0, false
	}
	return exp, true
}

func (s *sessionStore) valid(token string, now time.Time, ver string) bool {
	exp, ok := s.expOf(token, ver)
	if !ok || exp <= now.Unix() {
		return false
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	_, revoked := s.dead[token]
	return !revoked
}

// del 把 token 记进黑名单，顺手清掉已过期的记录。
func (s *sessionStore) del(token, ver string) {
	exp, ok := s.expOf(token, ver)
	if !ok {
		return
	}
	now := time.Now()
	s.mu.Lock()
	for t, e := range s.dead {
		if e.Before(now) {
			delete(s.dead, t)
		}
	}
	s.dead[token] = time.Unix(exp, 0)
	s.mu.Unlock()
}

type loginIn struct {
	Username string `json:"username"`
	Password string `json:"password"`
}

// login 控制台自己的账号：库里优先，没配则回落到 CONSOLE_USER / CONSOLE_PASS。
// 首次用 env 密码登录成功后把账号写进库，之后在「账号安全」页改。
func (s *Server) login(w http.ResponseWriter, r *http.Request) {
	if s.cfgGet(keyConsolePassHash) == "" && s.cfg.ConsolePass == "" {
		fail(w, http.StatusInternalServerError, "服务端未配置 CONSOLE_PASS")
		return
	}
	var in loginIn
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<10)).Decode(&in); err != nil {
		fail(w, http.StatusBadRequest, "请求体不是合法 JSON")
		return
	}
	// 前端登录页只收密码，所以用户名留空时按当前用户名处理；带上用户名就必须对得上。
	user := s.accountUser()
	userOK := strings.TrimSpace(in.Username) == "" || strings.TrimSpace(in.Username) == user
	if !userOK || !s.checkLoginPass(in.Password) {
		fail(w, http.StatusUnauthorized, "用户名或密码不对")
		return
	}
	s.migrateEnvAccount()
	token := s.sess.issue(time.Now(), s.sessionVer())
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    token,
		Path:     "/",
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
		MaxAge:   int(s.sess.ttl.Seconds()),
	})
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) logout(w http.ResponseWriter, r *http.Request) {
	if c, err := r.Cookie(cookieName); err == nil {
		s.sess.del(c.Value, s.sessionVer())
	}
	clearCookie(w)
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// admin 是认证中间件：没登录就 401，前端 api() 收到 401 会跳登录页。
func (s *Server) admin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		c, err := r.Cookie(cookieName)
		if err != nil || !s.sess.valid(c.Value, time.Now(), s.sessionVer()) {
			fail(w, http.StatusUnauthorized, "未登录或登录已过期")
			return
		}
		next(w, r)
	}
}

func clearCookie(w http.ResponseWriter) {
	http.SetCookie(w, &http.Cookie{
		Name:     cookieName,
		Value:    "",
		Path:     "/",
		HttpOnly: true,
		SameSite: http.SameSiteLaxMode,
		MaxAge:   -1,
	})
}
