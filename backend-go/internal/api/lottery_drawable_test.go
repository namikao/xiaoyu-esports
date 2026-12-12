package api

import (
	"path/filepath"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 卡密池空了就别再抽中它：抽中却发不出卡，只会被降级成「谢谢参与」，
// 用户既看不到卡密、中奖记录里也查不到。
func TestLotteryDrawablePrizesSkipsEmptyCardPool(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.lotteryInit()

	if _, err := st.DB.Exec(`DELETE FROM lottery_prizes`); err != nil {
		t.Fatalf("reset prizes: %v", err)
	}
	for _, p := range []struct{ name, kind, poolName, poolProject string }{
		{"10 积分", "points", "", ""},
		{"破晓天卡", "card", "破晓天卡", "小雨电竞"},
	} {
		if _, err := st.DB.Exec(
			`INSERT INTO lottery_prizes(mode,name,kind,value,weight,enabled,sort_order,created_at,updated_at,pool_name,pool_project)`+
				` VALUES ('paid',?,?,10,1,1,0,'2026-01-01 00:00:00','2026-01-01 00:00:00',?,?)`,
			p.name, p.kind, p.poolName, p.poolProject,
		); err != nil {
			t.Fatalf("seed %s: %v", p.name, err)
		}
	}

	names := func() []string {
		prizes, err := lotteryDrawablePrizes(st.DB, "paid")
		if err != nil {
			t.Fatalf("drawable: %v", err)
		}
		out := make([]string, 0, len(prizes))
		for _, p := range prizes {
			out = append(out, p.Name)
		}
		return out
	}

	if got := names(); len(got) != 1 || got[0] != "10 积分" {
		t.Fatalf("空池的卡密奖应被剔除，实际 %v", got)
	}

	if _, err := st.DB.Exec(
		`INSERT INTO lottery_cards(prize_id,code,name,project,created_at)` +
			` VALUES (0,'CARD-1','破晓天卡','小雨电竞','2026-01-01 00:00:00')`,
	); err != nil {
		t.Fatalf("seed card: %v", err)
	}
	if got := names(); len(got) != 2 {
		t.Fatalf("补货后卡密奖应回到奖池，实际 %v", got)
	}

	// 卡密被抢空时，返回给用户的名字不能还是那个奖品名。
	if got := lotteryWonName(lotteryPrize{Name: "破晓天卡", Kind: "card"}, "none"); got != "谢谢参与" {
		t.Fatalf("空卡密名字 = %q", got)
	}
	if got := lotteryWonName(lotteryPrize{Name: "10 积分", Kind: "points"}, "points"); got != "10 积分" {
		t.Fatalf("正常奖品名 = %q", got)
	}
}
