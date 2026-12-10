package api

import (
	"net/http"
	"strings"
	"time"
)

// 蓝奏云缓存：列表进 game_versions，超过 6 小时标 stale（只是提示，不拦请求）。
const gameStaleAfter = 6 * time.Hour

func (s *Server) registerGame(m *http.ServeMux) {
	m.HandleFunc("GET /api/v1/game/versions", s.publicGameVersions)
	m.HandleFunc("GET /api/v1/game/apk", s.publicGameAPK)
	m.HandleFunc("POST /api/admin/game/refresh", s.requireAdmin(s.adminGameRefresh))
}

type gameVersion struct {
	Key  string `json:"key"`
	Name string `json:"name"`
	Size int64  `json:"size"`
}

func (s *Server) publicGameVersions(w http.ResponseWriter, r *http.Request) {
	app := orDefault(strings.TrimSpace(r.URL.Query().Get("app")), "bob")
	rows, err := s.Store.DB.Query(
		`SELECT key, name, size, fetched_at FROM game_versions WHERE app=? ORDER BY name ASC`, app)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取版本缓存失败")
		return
	}
	defer rows.Close()

	items := []gameVersion{}
	updated := ""
	for rows.Next() {
		var v gameVersion
		var at string
		if err := rows.Scan(&v.Key, &v.Name, &v.Size, &at); err != nil {
			fail(w, http.StatusInternalServerError, "读取版本缓存失败")
			return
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
	writeJSON(w, http.StatusOK, map[string]any{
		"items": items, "updated_at": updated, "stale": stale,
	})
}

func (s *Server) adminGameRefresh(w http.ResponseWriter, r *http.Request) {
	files, err := s.Lanzou.List()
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

	if _, err := tx.Exec(`DELETE FROM game_versions WHERE app='bob'`); err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	stmt, err := tx.Prepare(`INSERT OR REPLACE INTO game_versions(app, key, name, size, fetched_at)
		VALUES ('bob',?,?,?,?)`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "写入版本缓存失败")
		return
	}
	defer stmt.Close()
	for _, f := range files {
		if _, err := stmt.Exec(f.Key, f.Name, f.Size, t); err != nil {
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

// publicGameAPK 实时把蓝奏文件 key 换成直链，302 给客户端自己下；
// 换链失败一律 502（不 500、不 panic），错误体是 {"error":"短原因"}。
func (s *Server) publicGameAPK(w http.ResponseWriter, r *http.Request) {
	key := strings.TrimSpace(r.URL.Query().Get("key"))
	if key == "" {
		writeJSON(w, http.StatusBadRequest, map[string]any{"error": "缺少 key"})
		return
	}
	link, err := s.Lanzou.Direct(key)
	if err != nil {
		writeJSON(w, http.StatusBadGateway, map[string]any{"error": err.Error()})
		return
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Location", link)
	w.WriteHeader(http.StatusFound)
}
