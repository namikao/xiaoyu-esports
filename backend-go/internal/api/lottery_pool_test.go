package api

import (
	"encoding/json"
	"net/http/httptest"
	"path/filepath"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 发奖顺序：绑了池只从池里取；没绑池先按 prize_id、再落到通用池。
func TestLotteryTakeCardPoolOrder(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.lotteryInit()

	tx, err := st.DB.Begin()
	if err != nil {
		t.Fatalf("begin: %v", err)
	}
	defer func() { _ = tx.Rollback() }()

	for _, c := range []struct {
		prizeID       int64
		name, project string
		code          string
	}{
		{0, "破晓天卡", "破晓", "POOL-A"},
		{0, "周卡", "破晓", "POOL-B"},
		{9, "", "", "BOUND-9"},
		{0, "", "", "GENERIC"},
	} {
		if _, err := tx.Exec(
			`INSERT INTO lottery_cards(prize_id, code, name, project, created_at) VALUES (?,?,?,?,'2026-01-01 00:00:00')`,
			c.prizeID, c.code, c.name, c.project,
		); err != nil {
			t.Fatalf("seed: %v", err)
		}
	}

	// 1. 绑池：只取本池，取完后不跨池兜底。
	poolPrize := lotteryPrize{ID: 9, PoolName: "破晓天卡", PoolProject: "破晓"}
	got, err := lotteryTakeCard(tx, poolPrize, 100)
	if err != nil || got.Code != "POOL-A" || got.Name != "破晓天卡" {
		t.Fatalf("绑池取到 %+v / %v", got, err)
	}
	if got, err := lotteryTakeCard(tx, poolPrize, 101); err != nil || got.Code != "" {
		t.Fatalf("池空后应取不到，实际 %+v / %v", got, err)
	}

	// 2. 未绑池：先 prize_id 绑定，再通用池（prize_id=0 的所有未用卡密，含各池导入的）。
	got, err = lotteryTakeCard(tx, lotteryPrize{ID: 9}, 102)
	if err != nil || got.Code != "BOUND-9" {
		t.Fatalf("prize_id 绑定取到 %+v / %v", got, err)
	}
	got, err = lotteryTakeCard(tx, lotteryPrize{ID: 9}, 103)
	if err != nil || got.Code != "POOL-B" {
		t.Fatalf("通用池兜底取到 %+v / %v", got, err)
	}
	// 3. 奖品没绑定（ID=0）：直接吃通用池。
	if got, err := lotteryTakeCard(tx, lotteryPrize{}, 104); err != nil || got.Code != "GENERIC" {
		t.Fatalf("ID=0 取到 %+v / %v", got, err)
	}
}

// 池列表：(name, project) 聚合未用/已用，没名字的老卡密不算池。
func TestAdminLotteryPools(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.ServiceKey = "test-key"
	s.lotteryInit()

	for _, c := range []struct {
		name, project, code string
		used                int64
	}{
		{"破晓天卡", "破晓", "A1", 0},
		{"破晓天卡", "破晓", "A2", 7},
		{"周卡", "破晓", "B1", 0},
		{"", "", "LEGACY", 0},
	} {
		if _, err := st.DB.Exec(
			`INSERT INTO lottery_cards(prize_id, code, name, project, used_by, created_at)`+
				` VALUES (0,?,?,?,?,'2026-01-01 00:00:00')`,
			c.code, c.name, c.project, c.used,
		); err != nil {
			t.Fatalf("seed: %v", err)
		}
	}

	req := httptest.NewRequest("GET", "/api/admin/lottery/pools", nil)
	req.Header.Set("X-Service-Key", "test-key")
	rec := httptest.NewRecorder()
	s.requireAdmin(s.adminLotteryPools)(rec, req)
	if rec.Code != 200 {
		t.Fatalf("status %d: %s", rec.Code, rec.Body.String())
	}
	var out struct {
		Items []struct {
			Name, Project string
			Unused, Used  int64
			Total         int64
		} `json:"items"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &out); err != nil {
		t.Fatalf("json: %v", err)
	}
	got := map[string][3]int64{}
	for _, it := range out.Items {
		got[it.Name+"/"+it.Project] = [3]int64{it.Unused, it.Used, it.Total}
	}
	if len(got) != 2 {
		t.Fatalf("池数量 = %d, %v", len(got), got)
	}
	if got["破晓天卡/破晓"] != [3]int64{1, 1, 2} || got["周卡/破晓"] != [3]int64{1, 0, 1} {
		t.Fatalf("聚合结果 %v", got)
	}
}
