package api

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"sync"
	"time"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
	"github.com/namikao/xiaoyu-esports/backend-go/internal/lanzou"
)

const (
	cookieName  = "sid"
	sessionDays = 7
	modulePkg   = "com.debuggc.module"
)

type Server struct {
	Store      *db.Store
	ServiceKey string
	AdminPass  string
	SoDir      string
	ApkDir     string
	InjectDir  string
	Lanzou     map[string]*lanzou.Client // app → 蓝奏分享（bob / poxiao）

	SmtpUser string
	SmtpPass string
	SmtpHost string
	SmtpPort int

	mailMu      sync.Mutex
	lastMailErr string
}

func New(st *db.Store) *Server {
	port, _ := strconv.Atoi(os.Getenv("SMTP_PORT"))
	if port <= 0 {
		port = 465
	}
	host := os.Getenv("SMTP_HOST")
	if host == "" {
		host = "smtp.qq.com"
	}
	return &Server{
		Store:      st,
		ServiceKey: os.Getenv("SERVICE_KEY"),
		AdminPass:  os.Getenv("ADMIN_PASSWORD"),
		SoDir:      envOr("SO_DIR", filepath.Join("data", "so")),
		ApkDir:     envOr("APK_DIR", filepath.Join("data", "apk")),
		InjectDir:  envOr("INJECT_DIR", filepath.Join("data", "inject")),
		Lanzou:     lanzou.NewFromEnv(),
		SmtpUser:   os.Getenv("SMTP_USER"),
		SmtpPass:   os.Getenv("SMTP_PASS"),
		SmtpHost:   host,
		SmtpPort:   port,
	}
}

func envOr(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

// Routes 注册所有路由。子模块各写一个 registerXxx，在这里调用。
func (s *Server) Routes() http.Handler {
	m := http.NewServeMux()

	// 公开接口
	m.HandleFunc("GET /api/v1/health", s.health)
	m.HandleFunc("GET /api/v1/config", s.getConfig)
	m.HandleFunc("GET /api/v1/version", s.publicVersion)
	m.HandleFunc("GET /api/v1/tutorial", s.publicTutorial)
	m.HandleFunc("GET /api/v1/announcements", s.listAnnouncements)
	m.HandleFunc("GET /api/v1/announcement/latest", s.latestAnnouncement)
	m.HandleFunc("POST /api/v1/feedback", s.submitFeedback)
	m.HandleFunc("GET /api/v1/start/modules", s.publicListModules)
	m.HandleFunc("GET /api/v1/start/modules/{id}/so", s.publicDownloadSO)
	m.HandleFunc("GET /api/v1/start/modules/{id}/apk", s.publicDownloadAPK)

	// 管理：会话与概览
	m.HandleFunc("POST /api/admin/login", s.adminLogin)
	m.HandleFunc("POST /api/admin/logout", s.adminLogout)
	m.HandleFunc("GET /api/admin/me", s.requireAdmin(s.adminMe))
	m.HandleFunc("GET /api/admin/stats", s.requireAdmin(s.adminStats))

	// 管理：公告 / 配置 / 反馈
	m.HandleFunc("GET /api/admin/announcements", s.requireAdmin(s.adminListAnnouncements))
	m.HandleFunc("POST /api/admin/announcements", s.requireAdmin(s.adminCreateAnnouncement))
	m.HandleFunc("PUT /api/admin/announcements/{id}", s.requireAdmin(s.adminUpdateAnnouncement))
	m.HandleFunc("DELETE /api/admin/announcements/{id}", s.requireAdmin(s.adminDeleteAnnouncement))
	m.HandleFunc("GET /api/admin/config", s.requireAdmin(s.adminGetConfig))
	m.HandleFunc("GET /api/admin/tutorial", s.requireAdmin(s.adminTutorial))
	m.HandleFunc("PUT /api/admin/config", s.requireAdmin(s.adminSetConfig))
	m.HandleFunc("GET /api/admin/feedback", s.requireAdmin(s.adminListFeedback))
	m.HandleFunc("PATCH /api/admin/feedback/{id}", s.requireAdmin(s.adminPatchFeedback))
	m.HandleFunc("PUT /api/admin/feedback/{id}", s.requireAdmin(s.adminPatchFeedback))

	// 管理：Start 模块（含 SO / APK 上传）
	m.HandleFunc("GET /api/admin/start/modules", s.requireAdmin(s.adminListModules))
	m.HandleFunc("POST /api/admin/start/modules", s.requireAdmin(s.adminCreateModule))
	m.HandleFunc("PUT /api/admin/start/modules/{id}", s.requireAdmin(s.adminUpdateModule))
	m.HandleFunc("DELETE /api/admin/start/modules/{id}", s.requireAdmin(s.adminDeleteModule))
	m.HandleFunc("POST /api/admin/start/modules/{id}/so", s.requireAdmin(s.adminUploadModuleSO))
	m.HandleFunc("POST /api/admin/start/modules/{id}/apk", s.requireAdmin(s.adminUploadModuleAPK))

	// 管理：SMTP
	m.HandleFunc("GET /api/admin/smtp", s.requireAdmin(s.adminGetSMTP))
	m.HandleFunc("POST /api/admin/smtp", s.requireAdmin(s.adminSetSMTP))
	m.HandleFunc("POST /api/admin/smtp/test", s.requireAdmin(s.adminTestSMTP))

	s.registerLottery(m)
	s.registerService(m)
	s.registerUsers(m)
	s.registerProfile(m)
	s.registerAdminUsers(m)
	s.registerInject(m)
	s.registerGame(m)

	return cors(m)
}

// cors 与 Python 的 allow_origins=["*"]（不带 credentials）一致。
func cors(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Access-Control-Allow-Origin", "*")
		w.Header().Set("Access-Control-Allow-Methods", "*")
		w.Header().Set("Access-Control-Allow-Headers", "*")
		if r.Method == http.MethodOptions {
			w.WriteHeader(http.StatusNoContent)
			return
		}
		next.ServeHTTP(w, r)
	})
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func fail(w http.ResponseWriter, code int, msg string) {
	writeJSON(w, code, map[string]any{"detail": msg})
}

func readJSON(r *http.Request, v any) error {
	return json.NewDecoder(r.Body).Decode(v)
}

func nowISO() string {
	return time.Now().In(cnTZ).Format("2006-01-02 15:04:05")
}

var cnTZ = time.FixedZone("CST", 8*3600)

// requireAdmin 允许两种身份：控制台带来的 x-service-key，或管理员自己的 sid 会话。
func (s *Server) requireAdmin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if s.ServiceKey != "" {
			got := r.Header.Get("X-Service-Key")
			if subtle.ConstantTimeCompare([]byte(got), []byte(s.ServiceKey)) == 1 {
				next(w, r)
				return
			}
		}
		c, err := r.Cookie(cookieName)
		if err != nil {
			fail(w, http.StatusUnauthorized, "未登录或登录已过期")
			return
		}
		ok, err := s.sessionValid(c.Value)
		if err != nil || !ok {
			fail(w, http.StatusUnauthorized, "未登录或登录已过期")
			return
		}
		next(w, r)
	}
}

func (s *Server) sessionValid(token string) (bool, error) {
	if token == "" {
		return false, nil
	}
	var exp int64
	err := s.Store.DB.QueryRow(`SELECT expires_at FROM sessions WHERE token=?`, token).Scan(&exp)
	if err != nil {
		return false, nil
	}
	return exp > time.Now().Unix(), nil
}

// newSessionToken 生成 sid token（32 字节，base64url 无填充）。
func newSessionToken() (string, error) {
	b := make([]byte, 32)
	if _, err := rand.Read(b); err != nil {
		return "", err
	}
	return base64.RawURLEncoding.EncodeToString(b), nil
}

func pathID(w http.ResponseWriter, r *http.Request) (int64, bool) {
	id, err := strconv.ParseInt(r.PathValue("id"), 10, 64)
	if err != nil || id <= 0 {
		fail(w, http.StatusNotFound, "Not Found")
		return 0, false
	}
	return id, true
}

// storedPath 只拼文件名，避免脏数据里的路径穿越。
func storedPath(dir, stored string) string {
	if stored == "" {
		return ""
	}
	return filepath.Join(dir, filepath.Base(stored))
}

func fileExists(p string) bool {
	if p == "" {
		return false
	}
	st, err := os.Stat(p)
	return err == nil && st.Mode().IsRegular()
}

func fileSize(p string) int64 {
	if !fileExists(p) {
		return 0
	}
	st, _ := os.Stat(p)
	return st.Size()
}

func trimBounded(s, field string, min, max int) (string, string) {
	if len([]rune(s)) < min {
		return "", fmt.Sprintf("%s 至少 %d 个字符", field, min)
	}
	if len([]rune(s)) > max {
		return "", fmt.Sprintf("%s 最多 %d 个字符", field, max)
	}
	return s, ""
}

func boolPtr(p *bool, def bool) bool {
	if p == nil {
		return def
	}
	return *p
}

func constTimeEqual(a, b string) bool {
	return subtle.ConstantTimeCompare([]byte(a), []byte(b)) == 1
}
