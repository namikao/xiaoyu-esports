package api

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

// /api/v1/tutorial：默认 9 图 2 视频；后台 JSON 坏了或为空必须回退默认，不能把空列表给 App。
func TestPublicTutorial(t *testing.T) {
	s := newTestServer(t)
	h := s.Routes()

	get := func() (int, tutorialList) {
		t.Helper()
		rec := httptest.NewRecorder()
		h.ServeHTTP(rec, httptest.NewRequest("GET", "/api/v1/tutorial", nil))
		var out tutorialList
		_ = json.Unmarshal(rec.Body.Bytes(), &out)
		return rec.Code, out
	}
	set := func(v string) {
		t.Helper()
		if _, err := s.Store.DB.Exec(
			`UPDATE app_config SET v=? WHERE k='tutorial_json'`, v); err != nil {
			t.Fatalf("set: %v", err)
		}
	}

	code, got := get()
	if code != http.StatusOK || len(got.Images) != 9 || len(got.Videos) != 2 {
		t.Fatalf("默认应为 9 图 2 视频，实际 HTTP %d %+v", code, got)
	}

	defVer := got.Version
	if len(defVer) != 12 {
		t.Fatalf("version 应是 12 位 hash，实际 %q", defVer)
	}

	set(`{"images":[{"name":"只有一张","url":"https://x/a.jpg"}],"videos":[]}`)
	if _, got := get(); len(got.Images) != 1 || got.Images[0].Name != "只有一张" || len(got.Videos) != 0 {
		t.Fatalf("后台配置应生效：%+v", got)
	} else if got.Version == defVer {
		t.Fatalf("内容变了 version 必须变：%q", got.Version)
	}

	for _, bad := range []string{"", "not json", `{"images":[],"videos":[]}`} {
		set(bad)
		if _, got := get(); len(got.Images) != 9 || len(got.Videos) != 2 {
			t.Fatalf("配置 %q 应回退默认：%+v", bad, got)
		}
	}
}

type tutorialList struct {
	Version   string         `json:"version"`
	UpdatedAt string         `json:"updated_at"`
	Images    []tutorialItem `json:"images"`
	Videos    []tutorialItem `json:"videos"`
}
