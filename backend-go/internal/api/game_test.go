package api

import (
	"net/http"
	"net/http/httptest"
	"testing"
)

// 手动上传项与蓝奏项共存：列表按 app 隔离，删除只动 manual 行。
func TestGameManualRows(t *testing.T) {
	s := newTestServer(t)
	s.ServiceKey = "test-key"
	h := s.Routes()

	exec := func(q string, args ...any) {
		t.Helper()
		if _, err := s.Store.DB.Exec(q, args...); err != nil {
			t.Fatalf("seed: %v", err)
		}
	}
	exec(`INSERT INTO game_versions(app,key,name,size,source,url,fetched_at)
		VALUES('bob','lz1','蓝奏.apk',1,'lanzou','','2026-01-01 00:00:00')`)
	exec(`INSERT INTO game_versions(app,key,name,size,source,url,fetched_at)
		VALUES('bob','manual-1','手动.apk',2,'manual','https://cdn.example/a.apk','2026-01-01 00:00:00')`)
	exec(`INSERT INTO game_versions(app,key,name,size,source,url,fetched_at)
		VALUES('poxiao','lz2','破晓.apk',3,'lanzou','','2026-01-01 00:00:00')`)

	items, _, _, err := s.gameList("bob")
	if err != nil || len(items) != 2 {
		t.Fatalf("bob 列表 %+v / %v", items, err)
	}
	if items[0].Source != "manual" || items[0].URL != "https://cdn.example/a.apk" {
		t.Fatalf("手动项应排前面并带 url：%+v", items[0])
	}
	if items, _, _, _ := s.gameList("poxiao"); len(items) != 1 || items[0].Key != "lz2" {
		t.Fatalf("app 应隔离：%+v", items)
	}

	del := func(key string) *httptest.ResponseRecorder {
		req := httptest.NewRequest("DELETE", "/api/admin/game/versions/"+key+"?app=bob", nil)
		req.Header.Set("X-Service-Key", "test-key")
		rec := httptest.NewRecorder()
		h.ServeHTTP(rec, req)
		return rec
	}
	if rec := del("lz1"); rec.Code != http.StatusNotFound {
		t.Fatalf("蓝奏项不该能删，实际 HTTP %d", rec.Code)
	}
	if rec := del("manual-1"); rec.Code != http.StatusOK {
		t.Fatalf("手动项删除失败：HTTP %d", rec.Code)
	}
	if items, _, _, _ := s.gameList("bob"); len(items) != 1 || items[0].Key != "lz1" {
		t.Fatalf("删后剩 %+v", items)
	}

	// 未知 app 直接 400，别让它落到默认值上。
	req := httptest.NewRequest("GET", "/api/admin/game/versions?app=xxx", nil)
	req.Header.Set("X-Service-Key", "test-key")
	rec := httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	if rec.Code != http.StatusBadRequest {
		t.Fatalf("未知 app 应该 400，实际 %d", rec.Code)
	}
}
