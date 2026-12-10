package api

import (
	"encoding/binary"
	"encoding/json"
	"net/http/httptest"
	"path/filepath"
	"testing"
	"time"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 一个只满足「64 位 AArch64 ELF」头的最小样本。
func aarch64SO() []byte {
	raw := make([]byte, 128)
	copy(raw, "\x7fELF")
	raw[4] = 2                                    // 64 位
	raw[5] = 1                                    // 小端
	binary.LittleEndian.PutUint16(raw[16:], 3)    // ET_DYN
	binary.LittleEndian.PutUint16(raw[18:], 0xB7) // EM_AARCH64
	return raw
}

func TestValidateInjectSO(t *testing.T) {
	if msg := validateInjectSO(aarch64SO()); msg != "" {
		t.Fatalf("合法的 arm64 SO 被拒：%s", msg)
	}
	if msg := validateInjectSO([]byte("not an elf at all, definitely not a shared object")); msg == "" {
		t.Fatal("非 ELF 应该被拒")
	}

	arm32 := aarch64SO()
	arm32[4] = 1 // 32 位
	if msg := validateInjectSO(arm32); msg == "" {
		t.Fatal("32 位 SO 应该被拒")
	}

	x86 := aarch64SO()
	binary.LittleEndian.PutUint16(x86[18:], 0x3E) // EM_X86_64
	if msg := validateInjectSO(x86); msg == "" {
		t.Fatal("x86_64 SO 应该被拒")
	}

	if msg := validateInjectSO([]byte("\x7fELF\x02\x01")); msg == "" {
		t.Fatal("截断的 ELF 应该被拒")
	}
}

func newTestServer(t *testing.T) *Server {
	t.Helper()
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	t.Cleanup(func() { st.DB.Close() })
	return New(st)
}

func TestGameVersionsCacheAndStale(t *testing.T) {
	s := newTestServer(t)

	// 空库：stale=true
	var got struct {
		Items     []gameVersion `json:"items"`
		UpdatedAt string        `json:"updated_at"`
		Stale     bool          `json:"stale"`
	}
	decode := func() {
		rec := httptest.NewRecorder()
		s.publicGameVersions(rec, httptest.NewRequest("GET", "/api/v1/game/versions?app=bob", nil))
		if rec.Code != 200 {
			t.Fatalf("HTTP %d", rec.Code)
		}
		if err := json.Unmarshal(rec.Body.Bytes(), &got); err != nil {
			t.Fatalf("解码: %v", err)
		}
	}
	decode()
	if !got.Stale || len(got.Items) != 0 {
		t.Fatalf("空库应 stale=true，实际 %+v", got)
	}

	ins := func(at string) {
		if _, err := s.Store.DB.Exec(
			`INSERT OR REPLACE INTO game_versions(app,key,name,size,fetched_at) VALUES ('bob','k1','01_a.apk',10,?)`, at); err != nil {
			t.Fatalf("seed: %v", err)
		}
	}
	ins(time.Now().In(cnTZ).Format("2006-01-02 15:04:05"))
	decode()
	if got.Stale || len(got.Items) != 1 || got.Items[0].Key != "k1" {
		t.Fatalf("新缓存应 stale=false，实际 %+v", got)
	}

	ins(time.Now().In(cnTZ).Add(-7 * time.Hour).Format("2006-01-02 15:04:05"))
	decode()
	if !got.Stale {
		t.Fatalf("7 小时前的缓存应 stale=true，实际 %+v", got)
	}
}
