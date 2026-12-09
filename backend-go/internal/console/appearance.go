package console

import (
	"database/sql"
	"encoding/json"
	"errors"
	"log"
	"net/http"
	"strings"
)

// BootIn / BgIn / ChatIn / GameIn / AppearanceIn（Python 版的名字）在 Go 里合成一个 Appearance。

type Boot struct {
	LogoURL    string `json:"logo_url"`
	LogoFit    string `json:"logo_fit"`
	DurationMS int    `json:"duration_ms"`
	ShowText   bool   `json:"show_text"`
}

type Bg struct {
	PortraitURL string `json:"portrait_url"`
	TabletURL   string `json:"tablet_url"`
}

type Chat struct {
	BgURL string `json:"bg_url"`
}

type Game struct {
	WheelBgURL   string `json:"wheel_bg_url"`
	ScratchBgURL string `json:"scratch_bg_url"`
	BoxBgURL     string `json:"box_bg_url"`
	BoxTheme     string `json:"box_theme"`
}

type Appearance struct {
	Boot      Boot   `json:"boot"`
	Bg        Bg     `json:"bg"`
	Chat      Chat   `json:"chat"`
	Game      Game   `json:"game"`
	ShopURL   string `json:"shop_url"`
	NoticeTip string `json:"notice_tip"`
}

func defaultAppearance() Appearance {
	return Appearance{
		Boot: Boot{LogoFit: "contain", DurationMS: 2600, ShowText: true},
		Game: Game{BoxTheme: "glass"},
	}
}

// APPS 与 Python 版一致；app_name 不在名单里就落回 xiaoyu。
var apps = []string{"xiaoyu"}

func appOf(name string) string {
	for _, a := range apps {
		if name == a {
			return name
		}
	}
	return "xiaoyu"
}

func slotURLs(d Appearance) []string {
	return []string{
		d.Boot.LogoURL,
		d.Bg.PortraitURL,
		d.Bg.TabletURL,
		d.Chat.BgURL,
		d.Game.WheelBgURL,
		d.Game.ScratchBgURL,
		d.Game.BoxBgURL,
	}
}

// readAppearance 把库里存的 JSON 叠在默认值上（缺的字段保留默认）。
func (s *Server) readAppearance(name string) (Appearance, int, string) {
	d := defaultAppearance()
	var raw, updated sql.NullString
	var ver sql.NullInt64
	err := s.db.QueryRow(`SELECT data, ver, updated_at FROM appearance WHERE app=?`, name).
		Scan(&raw, &ver, &updated)
	if err == nil {
		if json.Unmarshal([]byte(raw.String), &d) != nil {
			d = defaultAppearance()
		}
	} else if !errors.Is(err, sql.ErrNoRows) {
		log.Printf("console: 读外观失败: %v", err)
	}
	return d, int(ver.Int64), updated.String
}

func appearanceOut(d Appearance, ver int) map[string]any {
	return map[string]any{
		"boot":       d.Boot,
		"bg":         d.Bg,
		"chat":       d.Chat,
		"game":       d.Game,
		"shop_url":   d.ShopURL,
		"notice_tip": d.NoticeTip,
		"ver":        ver,
	}
}

// publicAppearance 给 App 拉配置用；shop_url / notice_tip 留空时取 8080 的 app_config。
func (s *Server) publicAppearance(w http.ResponseWriter, r *http.Request) {
	d, ver, _ := s.readAppearance(appOf(r.URL.Query().Get("app_name")))
	if d.ShopURL == "" || d.NoticeTip == "" {
		cfg := s.upstreamConfig()
		if d.ShopURL == "" {
			d.ShopURL = cfg["shop_url"]
		}
		if d.NoticeTip == "" {
			d.NoticeTip = cfg["notice_tip"]
		}
	}
	out := appearanceOut(d, ver)
	writeJSON(w, http.StatusOK, out)
}

func (s *Server) getAppearance(w http.ResponseWriter, r *http.Request) {
	name := appOf(r.URL.Query().Get("app_name"))
	d, ver, updated := s.readAppearance(name)
	out := appearanceOut(d, ver)
	out["app"] = name
	out["updated_at"] = updated
	writeJSON(w, http.StatusOK, out)
}

func (s *Server) putAppearance(w http.ResponseWriter, r *http.Request) {
	in := defaultAppearance() // 请求里没带的字段沿用默认值，和 Pydantic 一致
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 256<<10)).Decode(&in); err != nil {
		fail(w, http.StatusBadRequest, "请求体不是合法 JSON")
		return
	}
	for _, u := range slotURLs(in) {
		if u != "" && !strings.HasPrefix(u, "http://") && !strings.HasPrefix(u, "https://") {
			fail(w, http.StatusBadRequest, "图片地址必须以 http(s):// 开头")
			return
		}
	}
	if in.Boot.LogoFit != "contain" && in.Boot.LogoFit != "cover" {
		fail(w, http.StatusBadRequest, "logo_fit 只能是 contain / cover")
		return
	}
	if in.Game.BoxTheme != "glass" && in.Game.BoxTheme != "kraft" {
		fail(w, http.StatusBadRequest, "box_theme 只能是 glass / kraft")
		return
	}
	if in.Boot.DurationMS < 600 || in.Boot.DurationMS > 15000 {
		fail(w, http.StatusBadRequest, "duration_ms 必须在 600~15000")
		return
	}

	name := appOf(r.URL.Query().Get("app_name"))
	var cur sql.NullInt64
	_ = s.db.QueryRow(`SELECT ver FROM appearance WHERE app=?`, name).Scan(&cur)
	ver := int(cur.Int64) + 1
	data, _ := json.Marshal(in)
	if _, err := s.db.Exec(
		`INSERT INTO appearance(app, data, ver, updated_at) VALUES(?,?,?,?)
		 ON CONFLICT(app) DO UPDATE SET data=excluded.data, ver=excluded.ver, updated_at=excluded.updated_at`,
		name, string(data), ver, nowISO(),
	); err != nil {
		log.Printf("console: 保存外观失败: %v", err)
		fail(w, http.StatusInternalServerError, "保存失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "ver": ver})
}
