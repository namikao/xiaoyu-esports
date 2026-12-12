package api

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"crypto/tls"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"math/big"
	"mime"
	"net"
	"net/http"
	"net/smtp"
	"os"
	"strconv"
	"strings"
	"time"
)

// 邮箱验证码 / 密码登录，行为对齐 Python backend/app.py 的 /api/v1/auth/*。
func (s *Server) registerUsers(m *http.ServeMux) {
	m.HandleFunc("POST /api/v1/auth/send_code", s.authSendCode)
	m.HandleFunc("POST /api/v1/auth/register", s.authRegister)
	m.HandleFunc("POST /api/v1/auth/login", s.authLogin)
	m.HandleFunc("GET /api/v1/auth/me", s.authMe)
	m.HandleFunc("POST /api/v1/auth/reset_password", s.authResetPassword)
	m.HandleFunc("POST /api/v1/presence", s.presence)
}

const (
	qqDomain        = "@qq.com"
	pbkdf2Iter      = 120000
	codeCooldownSec = 55 // Python 用 55，提示文案写 60
	codeTTLSec      = 600
	defaultSMTPHost = "smtp.qq.com"
	defaultSMTPPort = 465
)

// ------------------------------- 密码哈希（兼容 Python pbkdf2$salt$hex） -------------------------------

func pbkdf2SHA256(password, salt []byte, iter, keyLen int) []byte {
	prf := hmac.New(sha256.New, password)
	hLen := prf.Size()
	blocks := (keyLen + hLen - 1) / hLen
	out := make([]byte, 0, blocks*hLen)
	u := make([]byte, hLen)
	t := make([]byte, hLen)
	for b := 1; b <= blocks; b++ {
		var idx [4]byte
		idx[0], idx[1], idx[2], idx[3] = byte(b>>24), byte(b>>16), byte(b>>8), byte(b)
		prf.Reset()
		prf.Write(salt)
		prf.Write(idx[:])
		u = prf.Sum(u[:0])
		copy(t, u)
		for i := 1; i < iter; i++ {
			prf.Reset()
			prf.Write(u)
			u = prf.Sum(u[:0])
			for j := range t {
				t[j] ^= u[j]
			}
		}
		out = append(out, t...)
	}
	return out[:keyLen]
}

func hashPwd(password, salt string) string {
	if salt == "" { // 与 Python `salt or token_hex(8)` 一致
		b := make([]byte, 8)
		_, _ = rand.Read(b)
		salt = hex.EncodeToString(b)
	}
	d := pbkdf2SHA256([]byte(password), []byte(salt), pbkdf2Iter, sha256.Size)
	return "pbkdf2$" + salt + "$" + hex.EncodeToString(d)
}

func verifyPwd(password, stored string) bool {
	parts := strings.SplitN(stored, "$", 3)
	if len(parts) != 3 {
		return false
	}
	return subtle.ConstantTimeCompare([]byte(hashPwd(password, parts[1])), []byte(stored)) == 1
}

// ------------------------------- 小工具 -------------------------------

func newToken() string {
	b := make([]byte, 24)
	_, _ = rand.Read(b)
	return base64.RawURLEncoding.EncodeToString(b)
}

func randomCode() string {
	n, err := rand.Int(rand.Reader, big.NewInt(1000000))
	if err != nil {
		return "000000"
	}
	return fmt.Sprintf("%06d", n.Int64())
}

func truncRunes(s string, n int) string {
	r := []rune(s)
	if len(r) > n {
		return string(r[:n])
	}
	return s
}

func nickOrDefault(email, nick string) string {
	if n := strings.TrimSpace(nick); n != "" {
		return truncRunes(n, 16)
	}
	return truncRunes(strings.SplitN(email, "@", 2)[0], 16)
}

func qqOf(email string) string {
	prefix := strings.SplitN(email, "@", 2)[0]
	if prefix == "" {
		return ""
	}
	for _, c := range prefix {
		if c < '0' || c > '9' {
			return ""
		}
	}
	return prefix
}

type publicUser struct {
	ID     int64  `json:"id"`
	Email  string `json:"email"`
	Nick   string `json:"nick"`
	QQ     string `json:"qq"`
	Avatar string `json:"avatar"`
}

// toPublicUser 头像优先用用户自己设的（users.avatar），否则回落到 QQ 头像。
func toPublicUser(id int64, email, nick, avatar string) publicUser {
	qq := qqOf(email)
	avatar = strings.TrimSpace(avatar)
	if avatar == "" && qq != "" {
		avatar = "https://q1.qlogo.cn/g?b=sdk&nk=" + qq + "&s=640"
	}
	return publicUser{ID: id, Email: email, Nick: nickOrDefault(email, nick), QQ: qq, Avatar: avatar}
}

func (s *Server) setting(key, def string) string {
	var v string
	if err := s.Store.DB.QueryRow(`SELECT value FROM settings WHERE key=?`, key).Scan(&v); err != nil {
		return def
	}
	return v
}

func firstNonEmpty(vals ...string) string {
	for _, v := range vals {
		if v != "" {
			return v
		}
	}
	return ""
}

func decodeBody(w http.ResponseWriter, r *http.Request, v any) error {
	defer r.Body.Close()
	return json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(v)
}

// tokenOf 兼容 "Bearer xxx" 与直接把 token 放进 Authorization 的用法。
func tokenOf(authorization string) string {
	if authorization == "" {
		return ""
	}
	parts := strings.SplitN(authorization, " ", 2)
	if len(parts) == 2 && strings.EqualFold(parts[0], "bearer") {
		return strings.TrimSpace(parts[1])
	}
	return strings.TrimSpace(authorization)
}

// userFromRequest 对应 Python 的 require_user。
func (s *Server) userFromRequest(r *http.Request) (publicUser, bool) {
	token := tokenOf(r.Header.Get("Authorization"))
	if token == "" {
		return publicUser{}, false
	}
	var u publicUser
	err := s.Store.DB.QueryRow(
		`SELECT u.id, u.email, u.nick, u.avatar FROM user_tokens t JOIN users u ON u.id = t.user_id WHERE t.token=? AND u.banned=0`,
		token,
	).Scan(&u.ID, &u.Email, &u.Nick, &u.Avatar)
	if err != nil {
		return publicUser{}, false
	}
	_, _ = s.Store.DB.Exec(`UPDATE users SET last_seen=? WHERE id=?`, nowISO(), u.ID)
	return toPublicUser(u.ID, u.Email, u.Nick, u.Avatar), true
}

// presenceOnlineSec 是「在线」判定窗口：App 前台每 45 秒心跳一次，两次没到就算离线。
const presenceOnlineSec = 90

// onlineAt 判断 last_seen_at（epoch 秒）是否还在线；0 表示 App 已明确上报离线。
func onlineAt(lastSeenAt, now int64) bool {
	return lastSeenAt > 0 && now-lastSeenAt < presenceOnlineSec
}

// presence 是 App 前台心跳：刷新 last_seen_at；切后台时带 ?offline=1 立即标记离线。
func (s *Server) presence(w http.ResponseWriter, r *http.Request) {
	u, ok := s.userFromRequest(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	at := time.Now().Unix()
	offline := r.URL.Query().Get("offline") == "1"
	if offline {
		at = 0
	}
	if _, err := s.Store.DB.Exec(`UPDATE users SET last_seen_at=? WHERE id=?`, at, u.ID); err != nil {
		fail(w, http.StatusInternalServerError, "更新在线状态失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "online": !offline})
}

// ------------------------------- 发信 -------------------------------

func (s *Server) smtpCreds() (user, pass, host string, port int) {
	user = firstNonEmpty(os.Getenv("SMTP_USER"), s.setting("smtp_user", ""))
	pass = firstNonEmpty(os.Getenv("SMTP_PASS"), s.setting("smtp_pass", ""))
	host = firstNonEmpty(os.Getenv("SMTP_HOST"), s.setting("smtp_host", ""), defaultSMTPHost)
	port = defaultSMTPPort
	if n, err := strconv.Atoi(firstNonEmpty(os.Getenv("SMTP_PORT"), s.setting("smtp_port", ""))); err == nil {
		port = n
	}
	return
}

func mailBody(toEmail, code, fromUser string) string {
	body := fmt.Sprintf(
		"你的 小雨电竞验证码：\n\n        【 %s 】\n\n10 分钟内有效。\n如果不是你本人操作，请忽略这封邮件。\n\n—— 小雨电竞",
		code,
	)
	enc := base64.StdEncoding.EncodeToString([]byte(body))
	var b strings.Builder
	fmt.Fprintf(&b, "From: %s <%s>\r\n", mime.BEncoding.Encode("utf-8", "小雨电竞"), fromUser)
	fmt.Fprintf(&b, "To: %s\r\n", toEmail)
	fmt.Fprintf(&b, "Subject: %s\r\n", mime.BEncoding.Encode("utf-8", "小雨电竞 · 注册验证码"))
	fmt.Fprintf(&b, "Date: %s\r\n", time.Now().Format(time.RFC1123Z))
	b.WriteString("MIME-Version: 1.0\r\nContent-Type: text/plain; charset=\"utf-8\"\r\nContent-Transfer-Encoding: base64\r\n\r\n")
	for len(enc) > 76 {
		b.WriteString(enc[:76])
		b.WriteString("\r\n")
		enc = enc[76:]
	}
	b.WriteString(enc)
	b.WriteString("\r\n")
	return b.String()
}

// sendMail 走 SMTP over TLS（465），对应 Python 的 smtplib.SMTP_SSL。
func (s *Server) sendMail(toEmail, code string) bool {
	return s.sendMailErr(toEmail, code) == nil
}

// sendMailErr 是 sendMail 的实现，保留失败原因供 /api/admin/smtp/test 返回。
func (s *Server) sendMailErr(toEmail, code string) error {
	user, pass, host, port := s.smtpCreds()
	if user == "" || pass == "" {
		return fmt.Errorf("未配置发件邮箱或授权码")
	}
	addr := net.JoinHostPort(host, strconv.Itoa(port))
	dialer := &net.Dialer{Timeout: 12 * time.Second}
	conn, err := tls.DialWithDialer(dialer, "tcp", addr, &tls.Config{ServerName: host})
	if err != nil {
		return err
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(20 * time.Second))
	c, err := smtp.NewClient(conn, host)
	if err != nil {
		return err
	}
	defer c.Close()
	if err := c.Auth(smtp.PlainAuth("", user, pass, host)); err != nil {
		return err
	}
	if err := c.Mail(user); err != nil {
		return err
	}
	if err := c.Rcpt(toEmail); err != nil {
		return err
	}
	wc, err := c.Data()
	if err != nil {
		return err
	}
	if _, err := wc.Write([]byte(mailBody(toEmail, code, user))); err != nil {
		_ = wc.Close()
		return err
	}
	if err := wc.Close(); err != nil {
		return err
	}
	return c.Quit()
}

// ------------------------------- handlers -------------------------------

func validQQEmail(email string) string {
	if !strings.HasSuffix(email, qqDomain) {
		return "请填写 QQ 邮箱（xxx@qq.com）"
	}
	prefix := strings.SplitN(email, "@", 2)[0]
	if len(prefix) < 5 || len(prefix) > 12 {
		return "QQ 邮箱前缀要是 QQ 号，例如 123456@qq.com"
	}
	for _, c := range prefix {
		if c < '0' || c > '9' {
			return "QQ 邮箱前缀要是 QQ 号，例如 123456@qq.com"
		}
	}
	return ""
}

type sendCodeIn struct {
	Email   string `json:"email"`
	Purpose string `json:"purpose"`
}

func (s *Server) authSendCode(w http.ResponseWriter, r *http.Request) {
	var in sendCodeIn
	if err := decodeBody(w, r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不对")
		return
	}
	email := strings.ToLower(strings.TrimSpace(in.Email))
	if msg := validQQEmail(email); msg != "" {
		fail(w, http.StatusBadRequest, msg)
		return
	}
	prefix := strings.SplitN(email, "@", 2)[0]
	purpose := strings.ToLower(strings.TrimSpace(in.Purpose))
	if purpose != "register" && purpose != "reset" {
		purpose = "register"
	}

	now := time.Now().Unix()
	var sentAt int64
	err := s.Store.DB.QueryRow(`SELECT sent_at FROM email_codes WHERE email=?`, email).Scan(&sentAt)
	if err == nil && now-sentAt < codeCooldownSec {
		fail(w, http.StatusTooManyRequests, "刚发过啦，60 秒后再试")
		return
	}
	var uid int64
	registered := s.Store.DB.QueryRow(`SELECT id FROM users WHERE email=?`, email).Scan(&uid) == nil
	if purpose == "register" && registered {
		fail(w, http.StatusConflict, "这个邮箱已经注册过了，直接登录吧")
		return
	}
	if purpose == "reset" && !registered {
		fail(w, http.StatusNotFound, "这个邮箱还没注册，请先去注册")
		return
	}

	code := randomCode()
	if _, err := s.Store.DB.Exec(
		`INSERT OR REPLACE INTO email_codes (email, code, expires_at, sent_at) VALUES (?,?,?,?)`,
		email, code, now+codeTTLSec, now,
	); err != nil {
		fail(w, http.StatusInternalServerError, "验证码保存失败")
		return
	}

	delivered := s.sendMail(email, code)
	body := map[string]any{
		"ok":     true,
		"sent":   delivered,
		"avatar": "https://q1.qlogo.cn/g?b=sdk&nk=" + prefix + "&s=640",
	}
	if !delivered {
		body["dev_code"] = code // 没配 SMTP 时回给前端显示「测试验证码」
	}
	writeJSON(w, http.StatusOK, body)
}

type registerIn struct {
	Email    string `json:"email"`
	Password string `json:"password"`
	Nick     string `json:"nick"`
	Code     string `json:"code"`
}

func (s *Server) authRegister(w http.ResponseWriter, r *http.Request) {
	var in registerIn
	if err := decodeBody(w, r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不对")
		return
	}
	email := strings.ToLower(strings.TrimSpace(in.Email))
	if msg := validQQEmail(email); msg != "" {
		fail(w, http.StatusBadRequest, msg)
		return
	}
	pwd := strings.TrimSpace(in.Password)
	if len(pwd) < 6 {
		fail(w, http.StatusBadRequest, "密码至少 6 位")
		return
	}
	code := strings.TrimSpace(in.Code)
	now := time.Now().Unix()

	var storedCode string
	var expires int64
	if err := s.Store.DB.QueryRow(`SELECT code, expires_at FROM email_codes WHERE email=?`, email).Scan(&storedCode, &expires); err != nil {
		fail(w, http.StatusBadRequest, "先点「获取验证码」")
		return
	}
	if expires < now {
		fail(w, http.StatusBadRequest, "验证码过期了，重新获取")
		return
	}
	if code != storedCode {
		fail(w, http.StatusBadRequest, "验证码不对")
		return
	}

	stamp := nowISO()
	var exists int64
	if err := s.Store.DB.QueryRow(`SELECT id FROM users WHERE email=?`, email).Scan(&exists); err == nil {
		fail(w, http.StatusConflict, "这个邮箱已经注册过了，直接登录吧")
		return
	}
	nick := nickOrDefault(email, in.Nick)
	res, err := s.Store.DB.Exec(
		`INSERT INTO users (email, nick, pwd_hash, last_seen, created_at) VALUES (?,?,?,?,?)`,
		email, nick, hashPwd(pwd, ""), stamp, stamp,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "注册失败")
		return
	}
	uid, _ := res.LastInsertId()
	token := newToken()
	if _, err := s.Store.DB.Exec(
		`INSERT INTO user_tokens (token, user_id, created_at) VALUES (?,?,?)`, token, uid, stamp,
	); err != nil {
		fail(w, http.StatusInternalServerError, "注册失败")
		return
	}
	_, _ = s.Store.DB.Exec(`DELETE FROM email_codes WHERE email=?`, email)

	writeJSON(w, http.StatusOK, map[string]any{
		"ok":    true,
		"token": token,
		"user":  toPublicUser(uid, email, nick, ""),
	})
}

type loginIn struct {
	Email    string `json:"email"`
	Password string `json:"password"`
}

func (s *Server) authLogin(w http.ResponseWriter, r *http.Request) {
	var in loginIn
	if err := decodeBody(w, r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不对")
		return
	}
	email := strings.ToLower(strings.TrimSpace(in.Email))
	var (
		uid     int64
		nick    string
		pwdHash string
		banned  int
	)
	err := s.Store.DB.QueryRow(`SELECT id, nick, pwd_hash, banned FROM users WHERE email=?`, email).
		Scan(&uid, &nick, &pwdHash, &banned)
	if err != nil || !verifyPwd(strings.TrimSpace(in.Password), pwdHash) {
		fail(w, http.StatusUnauthorized, "邮箱或密码不对")
		return
	}
	if banned != 0 {
		fail(w, http.StatusForbidden, "账号已被禁用")
		return
	}
	token := newToken()
	if _, err := s.Store.DB.Exec(
		`INSERT INTO user_tokens (token, user_id, created_at) VALUES (?,?,?)`, token, uid, nowISO(),
	); err != nil {
		fail(w, http.StatusInternalServerError, "登录失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":    true,
		"token": token,
		"user":  toPublicUser(uid, email, nick, ""),
	})
}

func (s *Server) authMe(w http.ResponseWriter, r *http.Request) {
	u, ok := s.userFromRequest(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "user": u})
}

type resetPasswordIn struct {
	Email    string `json:"email"`
	Password string `json:"password"`
	Code     string `json:"code"`
}

func (s *Server) authResetPassword(w http.ResponseWriter, r *http.Request) {
	var in resetPasswordIn
	if err := decodeBody(w, r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不对")
		return
	}
	email := strings.ToLower(strings.TrimSpace(in.Email))
	if !strings.HasSuffix(email, qqDomain) {
		fail(w, http.StatusBadRequest, "请填写 QQ 邮箱（xxx@qq.com）")
		return
	}
	pwd := strings.TrimSpace(in.Password)
	if len(pwd) < 6 {
		fail(w, http.StatusBadRequest, "密码至少 6 位")
		return
	}
	code := strings.TrimSpace(in.Code)
	now := time.Now().Unix()

	var uid int64
	if err := s.Store.DB.QueryRow(`SELECT id FROM users WHERE email=?`, email).Scan(&uid); err != nil {
		fail(w, http.StatusNotFound, "这个邮箱还没注册")
		return
	}
	var storedCode string
	var expires int64
	if err := s.Store.DB.QueryRow(`SELECT code, expires_at FROM email_codes WHERE email=?`, email).Scan(&storedCode, &expires); err != nil {
		fail(w, http.StatusBadRequest, "先点「获取验证码」")
		return
	}
	if expires < now {
		fail(w, http.StatusBadRequest, "验证码过期了，重新获取")
		return
	}
	if code != storedCode {
		fail(w, http.StatusBadRequest, "验证码不对")
		return
	}

	var err error
	if _, err = s.Store.DB.Exec(`UPDATE users SET pwd_hash=? WHERE email=?`, hashPwd(pwd, ""), email); err == nil {
		if _, err = s.Store.DB.Exec(`DELETE FROM email_codes WHERE email=?`, email); err == nil {
			_, err = s.Store.DB.Exec(`DELETE FROM user_tokens WHERE user_id=?`, uid)
		}
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "重置失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "message": "密码已重置，请用新密码登录"})
}
