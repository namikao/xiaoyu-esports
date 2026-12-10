package db

import (
	"crypto/rand"
	"database/sql"
	"encoding/hex"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"time"

	_ "modernc.org/sqlite"
)

// Schema 与 Python 版 SCHEMA + SOCIAL_SCHEMA 逐字一致（表名/列名/默认值），
// 保证和线上 211.db 共用同一份数据文件。
const Schema = `
CREATE TABLE IF NOT EXISTS meta (
    k TEXT PRIMARY KEY,
    v TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS announcements (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    summary TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL DEFAULT '',
    published INTEGER NOT NULL DEFAULT 1,
    pinned INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS app_config (
    k TEXT PRIMARY KEY,
    v TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS feedback (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    device_id TEXT NOT NULL DEFAULT '',
    app_version TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT '其他',
    contact TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'open',
    reply TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS sessions (
    token TEXT PRIMARY KEY,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    email TEXT NOT NULL UNIQUE,
    nick TEXT NOT NULL DEFAULT '',
    pwd_hash TEXT NOT NULL,
    last_seen TEXT NOT NULL DEFAULT '',
    last_seen_at INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    banned INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS user_tokens (
    token TEXT PRIMARY KEY,
    user_id INTEGER NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_tokens_user ON user_tokens(user_id);
CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS email_codes (
    email TEXT PRIMARY KEY,
    code TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    sent_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS start_modules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    badge INTEGER NOT NULL DEFAULT 0,
    online INTEGER NOT NULL DEFAULT 1,
    sort_order INTEGER NOT NULL DEFAULT 0,
    published INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_start_modules_sort ON start_modules(sort_order, id);
CREATE TABLE IF NOT EXISTS inject_libs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    project TEXT NOT NULL,
    name TEXT NOT NULL,
    version TEXT NOT NULL DEFAULT '',
    version_code INTEGER NOT NULL DEFAULT 0,
    abi TEXT NOT NULL DEFAULT 'arm64-v8a',
    entry TEXT NOT NULL DEFAULT '',
    target_pkg TEXT NOT NULL DEFAULT 'com.ztgame.bob',
    file_name TEXT NOT NULL DEFAULT '',
    stored_name TEXT NOT NULL DEFAULT '',
    size INTEGER NOT NULL DEFAULT 0,
    sha256 TEXT NOT NULL DEFAULT '',
    enabled INTEGER NOT NULL DEFAULT 1,
    notes TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_inject_project ON inject_libs(project, created_at);
CREATE TABLE IF NOT EXISTS game_versions (
    app TEXT NOT NULL,
    key TEXT NOT NULL,
    name TEXT NOT NULL DEFAULT '',
    size INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL DEFAULT 'lanzou',
    stored_name TEXT NOT NULL DEFAULT '',
    url TEXT NOT NULL DEFAULT '',
    fetched_at TEXT NOT NULL,
    PRIMARY KEY (app, key)
);
`

// 与 Python init_db() 的第一条公告/默认配置相同，只在空库时写入。
var defaultAnnouncement = [3]string{
	"致亲爱的用户家人们",
	"服务器在升级哦，你们反馈的卡顿，官方自掏腰包更换更快更流畅的服务器供家人们使用，" +
		"谢谢各位朋友们的支持，你们发的短视频我们都看到了，每一条建议我们都在认真核对。",
	"致亲爱的用户家人们：\n\n" +
		"最近大家反馈的卡顿问题，我们已经确认为服务器带宽与节点线路导致的，" +
		"官方自掏腰包把服务器整体升级到更高规格、更快更稳定的线路，预计近几日完成切换，" +
		"期间可能会有短暂波动，请大家耐心等待。\n\n" +
		"谢谢各位朋友们的支持，你们发的短视频和每一条留言我们都看到了。" +
		"后续我们会把公告、反馈、聊天等功能逐步接到这里，做到「有问题当场提，有更新第一时间知道」。\n\n" +
		"—— 小雨电竞 运营组",
}

// DefaultTutorialJSON 破晓参数/教学页的内容（App 原生渲染）：9 张参数图 + 2 个视频。
// 后台「App 配置」里可改；解析失败或为空时 /api/v1/tutorial 回退这份。
const DefaultTutorialJSON = `{"images":[` +
	`{"name":"点吐 · 合球延迟","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/diantu-delay.jpg"},` +
	`{"name":"交旋","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/jiaoxuan.webp"},` +
	`{"name":"旋转","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/xuanzhuan.jpg"},` +
	`{"name":"蛇手","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/sheshou.jpg"},` +
	`{"name":"全局锁","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/quanju-lock.jpg"},` +
	`{"name":"锁球","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/suoqiu.jpg"},` +
	`{"name":"指挥端的双端","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/zhihui-dual.jpg"},` +
	`{"name":"辅助端的双端","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/fuzhu-dual.jpg"},` +
	`{"name":"外包","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/img/waibao.jpg"}],` +
	`"videos":[` +
	`{"name":"破晓教程","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/poxiao-tutorial.mp4"},` +
	`{"name":"脚本使用教程","url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial/script-tutorial.mp4"}]}`

var defaultConfig = [][2]string{
	{"app_min_version", "1"},
	{"announcement_sound", "0"},
	{"shop_url", "https://www.391fk.com/shop/ams"},
	{"notice_tip", ""},
	// 破晓参数/教学：App 用内置浏览器打开；空字符串表示隐藏入口。
	{"tutorial_url", "https://share.feijipan.com/s/gUy7qCeY"},
	// 可直接播放的托管教学页（App 里「直接看」用这个）。
	{"tutorial_mirror_url", "http://189.105.81.196:8081/tutorial.html"},
	// 破晓参数/教学页内容（App 原生渲染）：images / videos 列表。
	{"tutorial_json", DefaultTutorialJSON},
	// 破晓售后群 / 交流群：Start 页一键加群，留空隐藏对应卡片。
	{"poxiao_after_sale_group", "1137354980"},
	{"poxiao_chat_group", "640609402"},
}

var cnTZ = time.FixedZone("CST", 8*3600)

func nowISO() string {
	return time.Now().In(cnTZ).Format("2006-01-02 15:04:05")
}

type Store struct {
	DB *sql.DB
}

// Open 打开 SQLite 并建表；DB_PATH 与 Python 版共用，默认 ./data/211.db。
func Open(path string) (*Store, error) {
	if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
		return nil, err
	}
	d, err := sql.Open("sqlite", path+"?_pragma=busy_timeout(5000)")
	if err != nil {
		return nil, err
	}
	d.SetMaxOpenConns(1) // SQLite 单写者，串行化避免 database is locked
	if _, err := d.Exec(Schema); err != nil {
		d.Close()
		return nil, err
	}
	s := &Store{DB: d}
	if err := s.ensureStartModuleColumns(); err != nil {
		d.Close()
		return nil, err
	}
	if err := s.ensureUserColumns(); err != nil {
		d.Close()
		return nil, err
	}
	if err := s.ensureGameColumns(); err != nil {
		d.Close()
		return nil, err
	}
	if err := s.seed(); err != nil {
		d.Close()
		return nil, err
	}
	return s, nil
}

// ensureStartModuleColumns 对应 Python 的 _ensure_start_module_so_columns（老库补列）。
func (s *Store) ensureStartModuleColumns() error {
	rows, err := s.DB.Query(`PRAGMA table_info(start_modules)`)
	if err != nil {
		return err
	}
	cols := map[string]bool{}
	for rows.Next() {
		var cid int
		var name, typ string
		var notnull, pk int
		var dflt sql.NullString
		if err := rows.Scan(&cid, &name, &typ, &notnull, &dflt, &pk); err != nil {
			rows.Close()
			return err
		}
		cols[name] = true
	}
	rows.Close()
	if err := rows.Err(); err != nil {
		return err
	}
	for _, c := range [][2]string{
		{"so_name", "TEXT NOT NULL DEFAULT ''"},
		{"so_stored", "TEXT NOT NULL DEFAULT ''"},
		{"apk_stored", "TEXT NOT NULL DEFAULT ''"},
	} {
		if !cols[c[0]] {
			if _, err := s.DB.Exec("ALTER TABLE start_modules ADD COLUMN " + c[0] + " " + c[1]); err != nil {
				return err
			}
		}
	}
	return nil
}

// ensureUserColumns 给线上老库补 banned / last_seen_at 列（新库建表时已含）；
// 重复执行会命中 duplicate column，忽略即可。
func (s *Store) ensureUserColumns() error {
	for _, c := range [][2]string{
		{"banned", "INTEGER NOT NULL DEFAULT 0"},
		{"last_seen_at", "INTEGER NOT NULL DEFAULT 0"},
	} {
		_, err := s.DB.Exec("ALTER TABLE users ADD COLUMN " + c[0] + " " + c[1])
		if err != nil && !strings.Contains(err.Error(), "duplicate column") {
			return err
		}
	}
	return nil
}

// ensureGameColumns 给老库补 source / stored_name / url（新库建表时已含）。
func (s *Store) ensureGameColumns() error {
	rows, err := s.DB.Query(`PRAGMA table_info(game_versions)`)
	if err != nil {
		return err
	}
	cols := map[string]bool{}
	for rows.Next() {
		var cid int
		var name, typ string
		var notnull, pk int
		var dflt sql.NullString
		if err := rows.Scan(&cid, &name, &typ, &notnull, &dflt, &pk); err != nil {
			rows.Close()
			return err
		}
		cols[name] = true
	}
	rows.Close()
	if err := rows.Err(); err != nil {
		return err
	}
	for _, c := range [][2]string{
		{"source", "TEXT NOT NULL DEFAULT 'lanzou'"},
		{"stored_name", "TEXT NOT NULL DEFAULT ''"},
		{"url", "TEXT NOT NULL DEFAULT ''"},
	} {
		if !cols[c[0]] {
			if _, err := s.DB.Exec("ALTER TABLE game_versions ADD COLUMN " + c[0] + " " + c[1]); err != nil {
				return err
			}
		}
	}
	return nil
}

func (s *Store) seed() error {
	t := nowISO()
	var n int
	if err := s.DB.QueryRow(`SELECT COUNT(*) FROM announcements`).Scan(&n); err != nil {
		return err
	}
	if n == 0 {
		if _, err := s.DB.Exec(
			`INSERT INTO announcements(title, summary, content, published, pinned, created_at, updated_at)
			 VALUES (?,?,?,1,1,?,?)`,
			defaultAnnouncement[0], defaultAnnouncement[1], defaultAnnouncement[2], t, t,
		); err != nil {
			return err
		}
	}
	for _, kv := range defaultConfig {
		if _, err := s.DB.Exec(
			`INSERT OR IGNORE INTO app_config(k, v, updated_at) VALUES (?,?,?)`, kv[0], kv[1], t,
		); err != nil {
			return err
		}
	}
	var dummy string
	err := s.DB.QueryRow(`SELECT v FROM meta WHERE k='secret'`).Scan(&dummy)
	if err == sql.ErrNoRows {
		b := make([]byte, 32)
		if _, err := rand.Read(b); err != nil {
			return err
		}
		if _, err := s.DB.Exec(`INSERT INTO meta(k, v) VALUES ('secret', ?)`, hex.EncodeToString(b)); err != nil {
			return err
		}
		return nil
	}
	if err != nil {
		return fmt.Errorf("read meta secret: %w", err)
	}
	return nil
}
