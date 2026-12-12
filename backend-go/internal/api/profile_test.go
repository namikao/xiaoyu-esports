package api

import (
	"encoding/json"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

func profileTestServer(t *testing.T) (*Server, string) {
	t.Helper()
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	t.Cleanup(func() { _ = st.DB.Close() })
	s := New(st)
	s.initProfile()

	res, err := st.DB.Exec(
		`INSERT INTO users(email, pwd_hash, nick, created_at) VALUES ('1@qq.com','x','old','2026-01-01 00:00:00')`)
	if err != nil {
		t.Fatalf("seed user: %v", err)
	}
	uid, _ := res.LastInsertId()
	if _, err := st.DB.Exec(
		`INSERT INTO user_tokens(token, user_id, created_at) VALUES ('tok',?,'2026-01-01 00:00:00')`, uid); err != nil {
		t.Fatalf("seed token: %v", err)
	}
	return s, "tok"
}

func TestProfileNickname(t *testing.T) {
	s, tok := profileTestServer(t)

	do := func(body string) *httptest.ResponseRecorder {
		req := httptest.NewRequest("POST", "/api/v1/profile/nickname", strings.NewReader(body))
		req.Header.Set("Authorization", "Bearer "+tok)
		req.Header.Set("Content-Type", "application/json")
		rec := httptest.NewRecorder()
		s.profileNickname(rec, req)
		return rec
	}

	if rec := do(`{"nick":"小雨"}`); rec.Code != 200 {
		t.Fatalf("正常昵称应通过，得到 %d %s", rec.Code, rec.Body.String())
	}
	var nick string
	if err := s.Store.DB.QueryRow(`SELECT nick FROM users WHERE id=1`).Scan(&nick); err != nil || nick != "小雨" {
		t.Fatalf("昵称没写进库: %q %v", nick, err)
	}

	if rec := do(`{"nick":"x"}`); rec.Code != 400 {
		t.Fatalf("太短应 400，得到 %d", rec.Code)
	}
	if rec := do(`{"nick":"` + strings.Repeat("长", 17) + `"}`); rec.Code != 400 {
		t.Fatalf("太长应 400，得到 %d", rec.Code)
	}

	// 后台关掉开关后应拒绝。
	if _, err := s.Store.DB.Exec(
		`UPDATE app_config SET v='0' WHERE k=?`, profileNickEditKey); err != nil {
		t.Fatalf("close switch: %v", err)
	}
	if rec := do(`{"nick":"还可以改吗"}`); rec.Code != 403 {
		t.Fatalf("开关关闭应 403，得到 %d", rec.Code)
	}
}

func TestProfileAvatarPresetURL(t *testing.T) {
	s, tok := profileTestServer(t)

	do := func(body string) *httptest.ResponseRecorder {
		req := httptest.NewRequest("POST", "/api/v1/profile/avatar", strings.NewReader(body))
		req.Header.Set("Authorization", "Bearer "+tok)
		req.Header.Set("Content-Type", "application/json")
		rec := httptest.NewRecorder()
		s.profileAvatar(rec, req)
		return rec
	}

	// 没配候选列表时，任何 URL 都不算预设。
	if rec := do(`{"url":"https://example.com/a.png"}`); rec.Code != 400 {
		t.Fatalf("不在列表里应 400，得到 %d", rec.Code)
	}

	if _, err := s.Store.DB.Exec(
		`UPDATE app_config SET v=? WHERE k=?`,
		"https://11123.cn-nb2.rains3.com/xiaoyu/media/a.png", avatarPresetsKey); err != nil {
		t.Fatalf("set presets: %v", err)
	}
	rec := do(`{"url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/a.png"}`)
	if rec.Code != 200 {
		t.Fatalf("列表里的头像应通过，得到 %d %s", rec.Code, rec.Body.String())
	}
	var out struct {
		User struct {
			Avatar string `json:"avatar"`
		} `json:"user"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &out); err != nil {
		t.Fatalf("json: %v", err)
	}
	if out.User.Avatar != "https://11123.cn-nb2.rains3.com/xiaoyu/media/a.png" {
		t.Fatalf("返回头像不对: %q", out.User.Avatar)
	}

	// 关掉开关后拒绝。
	if _, err := s.Store.DB.Exec(
		`UPDATE app_config SET v='0' WHERE k=?`, profileAvatarEditKey); err != nil {
		t.Fatalf("close switch: %v", err)
	}
	if rec := do(`{"url":"https://11123.cn-nb2.rains3.com/xiaoyu/media/a.png"}`); rec.Code != 403 {
		t.Fatalf("开关关闭应 403，得到 %d", rec.Code)
	}
}

// QQ 头像回落不能被自定义头像破坏。
func TestToPublicUserAvatarFallback(t *testing.T) {
	got := toPublicUser(1, "12345@qq.com", "n", "")
	if !strings.Contains(got.Avatar, "q1.qlogo.cn") {
		t.Fatalf("没设头像时应回落 QQ 头像，得到 %q", got.Avatar)
	}
	got = toPublicUser(1, "12345@qq.com", "n", "https://x/y.png")
	if got.Avatar != "https://x/y.png" {
		t.Fatalf("自定义头像应优先，得到 %q", got.Avatar)
	}
}
