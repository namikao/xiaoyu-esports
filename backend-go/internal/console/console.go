// Package console 是 8081 运营控制台后端（Python 版 console/backend/app.py 的 Go 移植）：
// 外观配置 + 素材 / APK 上传走对象存储，其余 /api/admin/* 反代到 127.0.0.1:8080。
// 环境变量见 console/backend/.env.example。
package console

import (
	"database/sql"
	"encoding/json"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/s3"
	_ "modernc.org/sqlite"
)

var cnTZ = time.FixedZone("CST", 8*3600)

func nowISO() string { return time.Now().In(cnTZ).Format("2006-01-02 15:04:05") }

const (
	cookieName = "sid"
	sessionTTL = 7 * 24 * time.Hour
	maxImage   = 8 << 20   // 8MB
	maxAPK     = 300 << 20 // 300MB
)

// Config 全部来自环境变量。
type Config struct {
	Upstream    string
	DBPath      string
	StaticDir   string
	ConsoleUser string
	ConsolePass string
	// ConsoleSecret 给会话 cookie 签名；没配时由 CONSOLE_PASS 派生，重启不变。
	ConsoleSecret string
	ServiceKey    string
	S3Endpoint    string
	S3Bucket      string
	S3Region      string
	S3Key         string
	S3Secret      string
	S3Prefix      string
	PublicBase    string
}

// ConfigFromEnv 读环境变量；工作目录有 .env 时先加载（不覆盖已有环境变量），
// 与 Python 版 _load_env() 的行为一致。
func ConfigFromEnv() Config {
	loadDotEnv(".env")
	return Config{
		Upstream:      strings.TrimRight(getenv("UPSTREAM", "http://127.0.0.1:8080"), "/"),
		DBPath:        getenv("DB_PATH", "data/console.db"),
		StaticDir:     getenv("STATIC_DIR", "../console/web/dist"),
		ConsoleUser:   getenv("CONSOLE_USER", "xiaoyu"),
		ConsolePass:   os.Getenv("CONSOLE_PASS"), // 没有默认值：仓库不留密码
		ConsoleSecret: os.Getenv("CONSOLE_SECRET"),
		ServiceKey:    os.Getenv("SERVICE_KEY"),
		S3Endpoint:    getenv("S3_ENDPOINT", "https://cn-nb2.rains3.com"),
		S3Bucket:      getenv("S3_BUCKET", "11123"),
		S3Region:      getenv("S3_REGION", "cn-nb2"),
		S3Key:         os.Getenv("S3_KEY"),
		S3Secret:      os.Getenv("S3_SECRET"),
		S3Prefix:      strings.Trim(getenv("S3_PREFIX", "xiaoyu/media"), "/"),
		PublicBase:    strings.TrimRight(getenv("PUBLIC_BASE", "https://11123.cn-nb2.rains3.com"), "/"),
	}
}

func getenv(k, def string) string {
	if v, ok := os.LookupEnv(k); ok {
		return v
	}
	return def
}

func loadDotEnv(path string) {
	b, err := os.ReadFile(path)
	if err != nil {
		return
	}
	for _, line := range strings.Split(string(b), "\n") {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") || !strings.Contains(line, "=") {
			continue
		}
		k, v, _ := strings.Cut(line, "=")
		k = strings.TrimSpace(k)
		v = strings.Trim(strings.TrimSpace(v), `"'`)
		if _, exists := os.LookupEnv(k); exists {
			continue
		}
		_ = os.Setenv(k, v)
	}
}

// Schema 与 Python 版一致，可以直接复用服务器上的 console.db。
const schema = `
CREATE TABLE IF NOT EXISTS media(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    skey TEXT UNIQUE,
    name TEXT,
    mime TEXT,
    size INTEGER,
    created_at TEXT
);
CREATE TABLE IF NOT EXISTS appearance(
    app TEXT PRIMARY KEY,
    data TEXT,
    ver INTEGER DEFAULT 0,
    updated_at TEXT
);
CREATE TABLE IF NOT EXISTS app_config(
    k TEXT PRIMARY KEY,
    v TEXT
);
`

type Server struct {
	cfg  Config
	db   *sql.DB
	sess *sessionStore

	s3Mu sync.Mutex
	s3c  *s3.Client

	cfgMu   sync.Mutex
	cfgData map[string]string
	cfgAt   time.Time

	proxy *http.Client
}

// New 打开控制台自己的 SQLite（与 8080 的库分开）并建表。
func New(cfg Config) (*Server, error) {
	if err := os.MkdirAll(filepath.Dir(cfg.DBPath), 0o755); err != nil {
		return nil, err
	}
	d, err := sql.Open("sqlite", cfg.DBPath+"?_pragma=busy_timeout(5000)")
	if err != nil {
		return nil, err
	}
	d.SetMaxOpenConns(1) // SQLite 单写者
	if _, err := d.Exec(schema); err != nil {
		d.Close()
		return nil, err
	}
	s := &Server{
		cfg: cfg,
		db:  d,
		proxy: &http.Client{
			Timeout: 180 * time.Second,
			// 与 httpx 默认一致：不跟 302，原样回给浏览器
			CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
		},
	}
	// 会话签名密钥要在打开库之后算：没配 CONSOLE_SECRET 时由库里（或 env）的密码派生。
	s.sess = newSessionStore(sessionSecret(cfg, s.cfgGet(keyConsolePassHash)), sessionTTL)
	return s, nil
}

// Routes 注册路由。字面路径优先于 /api/admin/{path...} 的通配反代。
func (s *Server) Routes() http.Handler {
	m := http.NewServeMux()

	m.HandleFunc("GET /api/v1/health", s.health)
	m.HandleFunc("GET /api/v1/appearance", s.publicAppearance)

	m.HandleFunc("POST /api/admin/login", s.login)
	m.HandleFunc("POST /api/admin/logout", s.logout)
	m.HandleFunc("GET /api/admin/account", s.admin(s.getAccount))
	m.HandleFunc("PUT /api/admin/account", s.admin(s.putAccount))

	m.HandleFunc("GET /api/admin/appearance", s.admin(s.getAppearance))
	m.HandleFunc("PUT /api/admin/appearance", s.admin(s.putAppearance))
	m.HandleFunc("GET /api/admin/media", s.admin(s.listMedia))
	m.HandleFunc("POST /api/admin/media", s.admin(s.uploadMedia))
	m.HandleFunc("DELETE /api/admin/media/{id}", s.admin(s.deleteMedia))
	m.HandleFunc("POST /api/admin/apk", s.admin(s.uploadAPK))
	m.HandleFunc("POST /api/admin/game/upload", s.admin(s.uploadGameAPK))
	m.HandleFunc("DELETE /api/admin/game/versions/{key}", s.admin(s.deleteGameVersion))

	for _, method := range []string{"GET", "POST", "PUT", "PATCH", "DELETE"} {
		m.HandleFunc(method+" /api/admin/{path...}", s.admin(s.proxyAdmin))
	}

	// 前端：/assets 单独挂，其余走 index.html
	if fi, err := os.Stat(filepath.Join(s.cfg.StaticDir, "assets")); err == nil && fi.IsDir() {
		m.Handle("GET /assets/{path...}", http.StripPrefix("/assets/",
			http.FileServer(http.Dir(filepath.Join(s.cfg.StaticDir, "assets")))))
	}
	m.HandleFunc("GET /{path...}", s.spa)

	return m
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	enc := json.NewEncoder(w)
	enc.SetEscapeHTML(false)
	_ = enc.Encode(v)
}

func fail(w http.ResponseWriter, code int, msg string) {
	writeJSON(w, code, map[string]string{"detail": msg})
}

// health 报自己活着，顺便探一下 8080 和对象存储配置。
func (s *Server) health(w http.ResponseWriter, r *http.Request) {
	up := false
	if resp, err := (&http.Client{Timeout: 2 * time.Second}).Get(s.cfg.Upstream + "/api/v1/health"); err == nil {
		up = resp.StatusCode == 200
		resp.Body.Close()
	}
	_ = r
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":       true,
		"upstream": up,
		"storage":  s.cfg.S3Key != "" && s.cfg.S3Secret != "",
	})
}

// upstreamConfig 读 8080 的 App 配置，给 shop_url / notice_tip 兜底；缓存 30 秒，失败也缓存。
func (s *Server) upstreamConfig() map[string]string {
	s.cfgMu.Lock()
	if s.cfgData != nil && time.Since(s.cfgAt) < 30*time.Second {
		d := s.cfgData
		s.cfgMu.Unlock()
		return d
	}
	s.cfgMu.Unlock()

	data := map[string]string{}
	if resp, err := (&http.Client{Timeout: 3 * time.Second}).Get(s.cfg.Upstream + "/api/v1/config"); err == nil {
		if resp.StatusCode == 200 {
			var m map[string]any
			if json.NewDecoder(resp.Body).Decode(&m) == nil {
				for k, v := range m {
					if sv, ok := v.(string); ok {
						data[k] = sv
					}
				}
			}
		}
		resp.Body.Close()
	}

	s.cfgMu.Lock()
	s.cfgData, s.cfgAt = data, time.Now()
	s.cfgMu.Unlock()
	return data
}
