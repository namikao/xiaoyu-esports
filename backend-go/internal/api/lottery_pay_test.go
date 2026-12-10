package api

import (
	"path/filepath"
	"strings"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 券 / 积分二选一扣费：pay=points 按 points_per_ticket 折算，其它按扣券；
// 失败时提示里要带上另一种支付方式还差多少。
func TestSpendTicketsOrPoints(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.lotteryInit()

	var userID int64
	res, err := st.DB.Exec(
		`INSERT INTO users(email, pwd_hash, nick, created_at) VALUES ('1@qq.com','x','t','2026-01-01 00:00:00')`)
	if err != nil {
		t.Fatalf("seed user: %v", err)
	}
	userID, _ = res.LastInsertId()

	set := func(points, tickets int64) {
		if _, err := st.DB.Exec(`UPDATE users SET points = ?, tickets = ? WHERE id = ?`, points, tickets, userID); err != nil {
			t.Fatalf("set: %v", err)
		}
	}
	spend := func(tickets int64, pay string) (int64, int64, error) {
		tx, err := st.DB.Begin()
		if err != nil {
			t.Fatalf("begin: %v", err)
		}
		p, k, err := s.spendTicketsOrPoints(tx, userID, tickets, pay)
		if err != nil {
			_ = tx.Rollback()
			return p, k, err
		}
		return p, k, tx.Commit()
	}
	balance := func() (int64, int64) {
		var p, k int64
		if err := st.DB.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, userID).Scan(&p, &k); err != nil {
			t.Fatalf("balance: %v", err)
		}
		return p, k
	}

	// 1. 用券（不传 pay 的老行为）
	set(0, 5)
	if p, k, err := spend(2, ""); err != nil || p != 0 || k != 2 {
		t.Fatalf("券支付 %d/%d %v", p, k, err)
	}
	if p, k := balance(); p != 0 || k != 3 {
		t.Fatalf("券支付后余额 %d/%d", p, k)
	}

	// 2. 用积分：2 张券 = 2000 分
	set(5000, 5)
	if p, k, err := spend(2, "points"); err != nil || p != 2000 || k != 0 {
		t.Fatalf("积分支付 %d/%d %v", p, k, err)
	}
	if p, k := balance(); p != 3000 || k != 5 {
		t.Fatalf("积分支付后余额 %d/%d", p, k)
	}

	// 3. 积分不够但券够：提示改用券
	set(100, 5)
	_, _, err = spend(2, "points")
	if err == nil || !strings.Contains(err.Error(), "积分不够，还差 1900 分（1 张券 = 1000 积分）") ||
		!strings.Contains(err.Error(), "可以改用抽奖券") {
		t.Fatalf("积分不足提示: %v", err)
	}

	// 4. 券不够、积分也不够：两边都报差额
	set(500, 0)
	_, _, err = spend(2, "ticket")
	if err == nil || !strings.Contains(err.Error(), "抽奖券不够，还差 2 张（可用积分抵）") ||
		!strings.Contains(err.Error(), "用积分也还差 1500 分") {
		t.Fatalf("券不足提示: %v", err)
	}

	// 5. 后台改兑换比例立即生效：50 分抵 1 张券
	if _, err := st.DB.Exec(
		`UPDATE app_config SET v = '50' WHERE k = 'lottery_points_per_ticket'`); err != nil {
		t.Fatalf("set rate: %v", err)
	}
	set(1000, 0)
	if p, _, err := spend(2, "points"); err != nil || p != 100 {
		t.Fatalf("新比例积分支付 %d %v", p, err)
	}
	set(0, 0)
	if _, _, err := spend(2, "points"); err == nil || !strings.Contains(err.Error(), "1 张券 = 50 积分") {
		t.Fatalf("新比例提示: %v", err)
	}
}
