package api

import (
	"net/http"
	"strconv"
)

// appConfig 读取 app_config 全表，键值原样返回（与 Python 一致）。
func (s *Server) appConfig() (map[string]string, error) {
	rows, err := s.Store.DB.Query(`SELECT k, v FROM app_config`)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := map[string]string{}
	for rows.Next() {
		var k, v string
		if err := rows.Scan(&k, &v); err != nil {
			return nil, err
		}
		out[k] = v
	}
	return out, rows.Err()
}

func (s *Server) getConfig(w http.ResponseWriter, r *http.Request) {
	cfg, err := s.appConfig()
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取配置失败")
		return
	}
	writeJSON(w, http.StatusOK, cfg)
}

// publicVersion App 启动时拉一次：version_code 大于本机版本就提示更新，force 时不可跳过。
func (s *Server) publicVersion(w http.ResponseWriter, r *http.Request) {
	cfg, err := s.appConfig()
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取配置失败")
		return
	}
	code, _ := strconv.Atoi(cfg["apk_version_code"])
	force := cfg["apk_force"]
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":           true,
		"version_code": code,
		"version_name": cfg["apk_version_name"],
		"force":        force == "1" || force == "true" || force == "yes",
		"url":          cfg["apk_url"],
		"notes":        cfg["apk_notes"],
	})
}

func (s *Server) adminGetConfig(w http.ResponseWriter, r *http.Request) {
	s.getConfig(w, r)
}

func (s *Server) adminSetConfig(w http.ResponseWriter, r *http.Request) {
	var in struct {
		Items map[string]string `json:"items"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	t := nowISO()
	for k, v := range in.Items {
		if _, err := s.Store.DB.Exec(
			`INSERT INTO app_config(k, v, updated_at) VALUES (?,?,?)
			 ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at`,
			k, v, t,
		); err != nil {
			fail(w, http.StatusInternalServerError, "保存配置失败")
			return
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}
