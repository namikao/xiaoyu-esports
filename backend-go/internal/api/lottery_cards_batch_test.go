package api

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strconv"
	"strings"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

func newLotteryTestServer(t *testing.T) *Server {
	t.Helper()
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	t.Cleanup(func() { st.DB.Close() })
	s := New(st)
	s.lotteryInit()
	return s
}

func seedCard(t *testing.T, s *Server, code, project string, usedBy int64) int64 {
	t.Helper()
	res, err := s.Store.DB.Exec(
		`INSERT INTO lottery_cards(prize_id, code, name, project, used_by, created_at)`+
			` VALUES (0,?,?,?,?,'2026-01-01 00:00:00')`,
		code, "测试卡", project, usedBy,
	)
	if err != nil {
		t.Fatalf("seed %s: %v", code, err)
	}
	id, _ := res.LastInsertId()
	return id
}

func itoa(v int64) string { return strconv.FormatInt(v, 10) }

func postBatch(t *testing.T, h http.HandlerFunc, body string) (int, map[string]any) {
	t.Helper()
	req := httptest.NewRequest(http.MethodPost, "/", strings.NewReader(body))
	w := httptest.NewRecorder()
	h(w, req)
	var out map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &out)
	return w.Code, out
}

// 批量删除只删未使用，已使用的报 skipped。
func TestBatchDeleteSkipsUsed(t *testing.T) {
	s := newLotteryTestServer(t)
	free := seedCard(t, s, "FREE-1", "破晓", 0)
	used := seedCard(t, s, "USED-1", "破晓", 7)
	other := seedCard(t, s, "FREE-2", "破晓", 0)

	code, out := postBatch(t, s.adminLotteryBatchDelCards,
		`{"ids":[`+itoa(free)+`,`+itoa(used)+`,`+itoa(free)+`]}`)
	if code != http.StatusOK {
		t.Fatalf("status %d: %v", code, out)
	}
	if out["deleted"].(float64) != 1 || out["skipped"].(float64) != 1 {
		t.Fatalf("deleted/skipped = %v/%v", out["deleted"], out["skipped"])
	}
	if s.lotteryCount(s.Store.DB,
		`SELECT COUNT(*) FROM lottery_cards WHERE id=?`, free) != 0 {
		t.Fatal("未使用的卡密没删掉")
	}
	if s.lotteryCount(s.Store.DB,
		`SELECT COUNT(*) FROM lottery_cards WHERE id=?`, used) != 1 {
		t.Fatal("已使用的卡密不该被删")
	}
	if s.lotteryCount(s.Store.DB,
		`SELECT COUNT(*) FROM lottery_cards WHERE id=?`, other) != 1 {
		t.Fatal("没选中的卡密不该被删")
	}
}

// clear-used 只清已使用，且能按项目限定。
func TestClearUsedByProject(t *testing.T) {
	s := newLotteryTestServer(t)
	seedCard(t, s, "A-USED", "破晓", 1)
	seedCard(t, s, "A-FREE", "破晓", 0)
	seedCard(t, s, "B-USED", "星火", 2)

	code, out := postBatch(t, s.adminLotteryClearUsedCards, `{"project":"破晓"}`)
	if code != http.StatusOK || out["deleted"].(float64) != 1 {
		t.Fatalf("status %d / %v", code, out)
	}
	if n := s.lotteryCount(s.Store.DB,
		`SELECT COUNT(*) FROM lottery_cards WHERE code='B-USED'`); n != 1 {
		t.Fatal("别的项目的已使用卡密不该被清")
	}
	if n := s.lotteryCount(s.Store.DB,
		`SELECT COUNT(*) FROM lottery_cards WHERE code='A-FREE'`); n != 1 {
		t.Fatal("未使用的卡密不该被清")
	}
}

// 导出按 status 筛选，一行一条原文。
func TestExportCardsPlainText(t *testing.T) {
	s := newLotteryTestServer(t)
	seedCard(t, s, "EXP-1", "破晓", 0)
	seedCard(t, s, "EXP-2", "破晓", 0)
	seedCard(t, s, "EXP-3", "破晓", 5)

	req := httptest.NewRequest(http.MethodGet, "/?status=unused&project=%E7%A0%B4%E6%99%93", nil)
	w := httptest.NewRecorder()
	s.adminLotteryExportCards(w, req)

	if ct := w.Header().Get("Content-Type"); !strings.HasPrefix(ct, "text/plain") {
		t.Fatalf("content-type = %q", ct)
	}
	if cd := w.Header().Get("Content-Disposition"); !strings.Contains(cd, "cards-") {
		t.Fatalf("content-disposition = %q", cd)
	}
	if got := w.Body.String(); got != "EXP-1\nEXP-2\n" {
		t.Fatalf("body = %q", got)
	}
}
