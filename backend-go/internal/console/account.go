package console

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"net/http"
	"strings"
)

// 控制台账号存在自己的库（app_config 表），不再靠改 systemd env 重启：
//
//	console_user       当前用户名
//	console_pass_hash  sha256$<salt hex>$<hash hex>，从不存明文
//	console_sess_ver   会话版本，改密码时换新，签发的旧 cookie 全部失效
//
// 这三项任一为空时回落到 env CONSOLE_USER / CONSOLE_PASS。
const (
	keyConsoleUser     = "console_user"
	keyConsolePassHash = "console_pass_hash"
	keySessionVer      = "console_sess_ver"
)

func (s *Server) cfgGet(key string) string {
	var v string
	if err := s.db.QueryRow(`SELECT v FROM app_config WHERE k=?`, key).Scan(&v); err != nil {
		return ""
	}
	return v
}

func (s *Server) cfgSet(key, val string) error {
	_, err := s.db.Exec(`INSERT INTO app_config(k,v) VALUES(?,?)
		ON CONFLICT(k) DO UPDATE SET v=excluded.v`, key, val)
	return err
}

func (s *Server) accountUser() string {
	if u := s.cfgGet(keyConsoleUser); u != "" {
		return u
	}
	return s.cfg.ConsoleUser
}

func (s *Server) sessionVer() string { return s.cfgGet(keySessionVer) }

// checkLoginPass 先认库里的 hash，没有 hash 时按 env 明文比对。
func (s *Server) checkLoginPass(pass string) bool {
	if h := s.cfgGet(keyConsolePassHash); h != "" {
		return checkPassword(pass, h)
	}
	if s.cfg.ConsolePass == "" {
		return false
	}
	return hmac.Equal([]byte(pass), []byte(s.cfg.ConsolePass))
}

// migrateEnvAccount 首次用 env 密码登录成功后，把账号落到库里，
// 之后重启只认库里的（env 改了也不影响已保存的账号）。
func (s *Server) migrateEnvAccount() {
	if s.cfgGet(keyConsolePassHash) != "" {
		return
	}
	_ = s.cfgSet(keyConsolePassHash, hashPassword(s.cfg.ConsolePass))
	if s.cfgGet(keyConsoleUser) == "" {
		_ = s.cfgSet(keyConsoleUser, s.cfg.ConsoleUser)
	}
}

func hashWithSalt(salt []byte, pass string) [32]byte {
	buf := make([]byte, 0, len(salt)+len(pass))
	buf = append(buf, salt...)
	buf = append(buf, pass...)
	return sha256.Sum256(buf)
}

// hashPassword 用随机 salt + sha256，格式 sha256$<salt hex>$<hash hex>。
func hashPassword(pass string) string {
	salt := make([]byte, 16)
	if _, err := rand.Read(salt); err != nil {
		panic(err) // 熵源坏了没法继续服务
	}
	sum := hashWithSalt(salt, pass)
	return "sha256$" + hex.EncodeToString(salt) + "$" + hex.EncodeToString(sum[:])
}

func checkPassword(pass, stored string) bool {
	parts := strings.Split(stored, "$")
	if len(parts) != 3 || parts[0] != "sha256" {
		return false
	}
	salt, err := hex.DecodeString(parts[1])
	if err != nil {
		return false
	}
	want, err := hex.DecodeString(parts[2])
	if err != nil {
		return false
	}
	sum := hashWithSalt(salt, pass)
	return hmac.Equal(sum[:], want)
}

func (s *Server) getAccount(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{"user": s.accountUser()})
}

type accountIn struct {
	CurrentPassword string `json:"current_password"`
	NewUsername     string `json:"new_username"`
	NewPassword     string `json:"new_password"`
}

// putAccount 改用户名 / 改密码，必须带当前密码。
// 改密码后换会话版本并清掉当前 cookie，前端提示重新登录。
func (s *Server) putAccount(w http.ResponseWriter, r *http.Request) {
	var in accountIn
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<10)).Decode(&in); err != nil {
		fail(w, http.StatusBadRequest, "请求体不是合法 JSON")
		return
	}
	if !s.checkLoginPass(in.CurrentPassword) {
		fail(w, http.StatusUnauthorized, "当前密码不对")
		return
	}
	user := strings.TrimSpace(in.NewUsername)
	pw := in.NewPassword
	switch {
	case user == "" && pw == "":
		fail(w, http.StatusBadRequest, "没有要修改的内容")
		return
	case user != "" && (len(user) < 2 || len(user) > 64):
		fail(w, http.StatusBadRequest, "用户名长度要在 2–64 之间")
		return
	case pw != "" && len(pw) < 6:
		fail(w, http.StatusBadRequest, "新密码至少 6 位")
		return
	}
	relogin := false
	if pw != "" {
		// 先换会话版本：即使后面写 hash 失败，也只是踢掉旧会话，不会留下旧密码仍可用的漏洞。
		if err := s.cfgSet(keySessionVer, randHex(16)); err != nil {
			fail(w, http.StatusInternalServerError, "保存失败，请重试")
			return
		}
		if err := s.cfgSet(keyConsolePassHash, hashPassword(pw)); err != nil {
			fail(w, http.StatusInternalServerError, "保存失败，请重试")
			return
		}
		clearCookie(w)
		relogin = true
	}
	if user != "" {
		if err := s.cfgSet(keyConsoleUser, user); err != nil {
			fail(w, http.StatusInternalServerError, "保存失败，请重试")
			return
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "user": s.accountUser(), "relogin": relogin})
}

func randHex(n int) string {
	b := make([]byte, n)
	if _, err := rand.Read(b); err != nil {
		panic(err) // 熵源坏了没法继续服务
	}
	return hex.EncodeToString(b)
}
