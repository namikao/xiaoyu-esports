package api

import (
	"net/http"
	"strings"
	"time"
)

// 蓝奏云缓存：列表进 game_versions，超过 6 小时标 stale（只是提示，不拦请求）。
const gameStaleAfter = 6 * time.Hour

// gameApps 两个蓝奏来源：球球大作战 / 破晓直装。
var gameApps = map[string]bool{"bob": true, "poxiao": true}

func (s *Server) registerGame(m *http.ServeMux) {
	m.HandleFunc("GET /api/v1/game/versions", s.publicGameVersions)
	m.HandleFunc("GET /api/v1/game/apk", s.publicGameAPK)
	m.HandleFunc("GET /api/admin/game/versions", s.requireAdmin(s.adminGameVersions))
	m.HandleFunc("POST /api/admin/game/refresh", s.requireAdmin(s.adminGameRefresh))
	m.HandleFunc("POST /api/admin/game/manual", s.requireAdmin(s.adminGameManual))
	m.HandleFunc("DELETE /api/admin/game/versions/{key}", s.requireAdmin(s.adminGameDelete))
}

type gameVersion struct {
	Key    string `json:"key"`
	Name   string `json:"name"`
	Size   int64  `json:"size"`
	Source string `json:"source"`
	URL    string `json:"url"`
}

// gameParam 取 ?app=，只认 bob / poxiao；缺省按 bob。
func gameParam(r *http.Request) (string, bool) {
	app := orDefault(strings.TrimSpace(r.URL.Query().Get("app")), "bob")
	return app, gameApps[app]
}

// gameList 读某个 app 的缓存列表（蓝奏 + 手动上传合并）。
func (s *Server) gameList(app string) ([]gameVersion, string, bool, error) {
	rows, err := s.Store.DB.Query(
		`SELECT key, name, size, source, url, fetched_at FROM game_versions
		 WHERE app=? ORDER BY source DESC, name ASC`, app)
	if err != nil {
		return nil, "", true, err
	}
	defer rows.Close()

	items := []gameVersion{}
	updated := ""
	for rows.Next() {
		var v gameVersion
		var at string
		if err := rows.Scan(&v.Key, &v.Name, &v.Size, &v.Source, &v.URL, &at); err != nil {
			return nil, "", true, err
		}
		if at > updated {
			updated = at
		}
		items = append(items, v)
	}
	stale := true
	if updated != "" {
		if t, err := time.ParseInLocation("2006-01-02 15:04:05", updated, cnTZ); err == nil {
			stale = time.Since(t) > gameStaleAfter
		}
	}
	return items, updated, stale, rows.Err()
}

func (s *Server) writeGameList(w http.ResponseWriter, app string) {
	items, updated, stale, err := s.gameList(app)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取版本缓存失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"items": items, "updated_at": updated, "stale": stale,
	})
}

func (s *Server) publicGameVersions(w http.ResponseWriter, r *http.Request) {
	app, ok := gameParam(r)
	if !ok {
		fail(w, http.StatusBadRequest, "app 只支持 bob / poxiao")
		return
	}
	s.writeGameList(w, app)
}

// adminGameVersions 控制台的列表接口（8081 只反代 /api/admin/*，这条不能少）。
func (s *Server) adminGameVersions(w http.ResponseWriter, r *http.Request) {
	s.publicGameVersions(w, r)
}

func (s *Server) adminGameRefresh(w http.ResponseWriter, r *http.Request) {
	app, ok := gameParam(r)
	if !ok {
		fail(w, http.StatusBadRequest, "app 只支持 bob / poxiao")
		return
	}
	client := s.Lanzou[app]
	if client == nil {
		fail(w, http.StatusInternalServerError, "没有配置该来源的蓝奏分享")
		return
	}
	files, err := client.List()
	if err != nil {
		fail(w, http.StatusBadGateway, "蓝奏抓取失败："+err.Error())
		return
	}
	t := nowISO()
	tx, err := s.Store.DB.Begin()
	if err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	defer tx.Rollback()

	// 只覆盖蓝奏行，手动上传的行不动
	if _, err := tx.Exec(`DELETE FROM game_versions WHERE app=? AND source='lanzou'`, app); err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	stmt, err := tx.Prepare(`INSERT OR REPLACE INTO game_versions
		(app, key, name, size, source, stored_name, url, fetched_at)
		VALUES (?,?,?,?,?,?,?,?)`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	defer stmt.Close()
	for _, f := range files {
		if _, err := stmt.Exec(app, f.Key, f.Name, f.Size, "lanzou", "", "", t); err != nil {
			fail(w, http.StatusInternalServerError, "写入版本缓存失败")
			return
		}
	}
	if err := tx.Commit(); err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "count": len(files), "updated_at": t})
}

// adminGameManual 由 8081 控制台上传对象存储后回调，记录一条手动上传项。
// 8080 自己不放 S3 凭证，所以只存 url。
func (s *Server) adminGameManual(w http.ResponseWriter, r *http.Request) {
	var in struct {
		App        string `json:"app"`
		Key        string `json:"key"`
		Name       string `json:"name"`
		Size       int64  `json:"size"`
		URL        string `json:"url"`
		StoredName string `json:"stored_name"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	in.App = strings.TrimSpace(in.App)
	in.Key = strings.TrimSpace(in.Key)
	in.Name = strings.TrimSpace(in.Name)
	if !gameApps[in.App] {
		fail(w, http.StatusBadRequest, "app 只支持 bob / poxiao")
		return
	}
	if in.Key == "" || in.Name == "" || !strings.HasPrefix(in.URL, "http") {
		fail(w, http.StatusBadRequest, "缺少 key / name / url")
		return
	}
	if _, err := s.Store.DB.Exec(
		`INSERT OR REPLACE INTO game_versions
		 (app, key, name, size, source, stored_name, url, fetched_at)
		 VALUES (?,?,?,?,?,?,?,?)`,
		in.App, in.Key, in.Name, in.Size, "manual", in.StoredName, in.URL, nowISO(),
	); err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminGameDelete(w http.ResponseWriter, r *http.Request) {
	app, ok := gameParam(r)
	if !ok {
		fail(w, http.StatusBadRequest, "app 只支持 bob / poxiao")
		return
	}
	key := strings.TrimSpace(r.PathValue("key"))
	if key == "" {
		fail(w, http.StatusBadRequest, "缺少 key")
		return
	}
	// 只删手动上传的行；蓝奏项由「抓取最新」整体覆盖
	var url string
	_ = s.Store.DB.QueryRow(
		`SELECT url FROM game_versions WHERE app=? AND key=? AND source='manual'`, app, key).Scan(&url)
	res, err := s.Store.DB.Exec(
		`DELETE FROM game_versions WHERE app=? AND key=? AND source='manual'`, app, key)
	if err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	n, _ := res.RowsAffected()
	if n == 0 {
		fail(w, http.StatusNotFound, "手动上传项不存在")
		return
	}
	// url 交给 8081 顺手删对象存储里的文件
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "url": url})
}

// publicGameApk 手动上传项 302 到对象存储；蓝奏项实时换直链。
// 换链失败一律 502（不 500、不 panic），错误体是 {"error":"短原因"}。
func (s *Server) publicGameAPK(w http.ResponseWriter, r *http.Request) {
	key := strings.TrimSpace(r.URL.Query().Get("key"))
	if key == "" {
		writeJSON(w, http.StatusBadRequest, map[string]any{"error": "缺少 key"})
		return
	}
	app, ok := gameParam(r)
	if !ok {
		writeJSON(w, http.StatusBadRequest, map[string]any{"error": "app 只支持 bob / poxiao"})
		return
	}

	var source, link string
	_ = s.Store.DB.QueryRow(
		`SELECT source, url FROM game_versions WHERE app=? AND key=?`, app, key).Scan(&source, &link)
	if source == "manual" && strings.HasPrefix(link, "http") {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("Location", link)
		w.WriteHeader(http.StatusFound)
		return
	}

	if strings.HasPrefix(link, "http") { // 缓存里有直链（理论上只有手动项），别再换
		w.Header().Set("Location", link)
		w.WriteHeader(http.StatusFound)
		return
	}
	client := s.Lanzou[app]
	if client == nil {
		writeJSON(w, http.StatusBadGateway, map[string]any{"error": "没有配置该来源的蓝奏分享"})
		return
	}
	direct, err := client.Direct(key)
	if err != nil {
		writeJSON(w, http.StatusBadGateway, map[string]any{"error": err.Error()})
		return
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Location", direct)
	w.WriteHeader(http.StatusFound)
}
