package api

import (
	"crypto/sha1"
	"encoding/hex"
	"encoding/json"
	"net/http"
	"strconv"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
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

type tutorialItem struct {
	Name string `json:"name"`
	URL  string `json:"url"`
}

// tutorialPayload /api/v1/tutorial 的完整响应。version 是内容 hash，
// App 拿它判断本地缓存要不要重下；updated_at 只是给后台看的。
type tutorialPayload struct {
	Version   string         `json:"version"`
	UpdatedAt string         `json:"updated_at"`
	Images    []tutorialItem `json:"images"`
	Videos    []tutorialItem `json:"videos"`
}

// tutorialData 解析 tutorial_json（坏或空就回退内置默认），再算出版本号。
func (s *Server) tutorialData() tutorialPayload {
	var out tutorialPayload
	cfg, err := s.appConfig()
	raw := ""
	if err == nil {
		raw = cfg["tutorial_json"]
		_ = s.Store.DB.QueryRow(`SELECT updated_at FROM app_config WHERE k='tutorial_json'`).Scan(&out.UpdatedAt)
	}
	body := struct {
		Images []tutorialItem `json:"images"`
		Videos []tutorialItem `json:"videos"`
	}{}
	if json.Unmarshal([]byte(raw), &body) != nil || len(body.Images)+len(body.Videos) == 0 {
		raw = db.DefaultTutorialJSON
		body = struct {
			Images []tutorialItem `json:"images"`
			Videos []tutorialItem `json:"videos"`
		}{}
		_ = json.Unmarshal([]byte(raw), &body)
	}
	if body.Images == nil {
		body.Images = []tutorialItem{}
	}
	if body.Videos == nil {
		body.Videos = []tutorialItem{}
	}
	sum := sha1.Sum([]byte(raw))
	out.Version = hex.EncodeToString(sum[:])[:12]
	out.Images = body.Images
	out.Videos = body.Videos
	return out
}

// publicTutorial 破晓参数/教学页内容：App 原生渲染 9 张参数图 + 2 个视频。
func (s *Server) publicTutorial(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, http.StatusOK, s.tutorialData())
}

// adminTutorial 后台配置页显示当前版本与更新时间。
func (s *Server) adminTutorial(w http.ResponseWriter, r *http.Request) {
	d := s.tutorialData()
	writeJSON(w, http.StatusOK, map[string]any{
		"version":    d.Version,
		"updated_at": d.UpdatedAt,
		"images":     len(d.Images),
		"videos":     len(d.Videos),
	})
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
