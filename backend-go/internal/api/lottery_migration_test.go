package api

import (
	"path/filepath"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 老库（lottery_cards 只有 id/prize_id/code/used_by/used_at/created_at）
// 原地升级两次不能报错，老数据保留，新列取默认空串。
func TestLotteryCardMigration(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()

	legacy := []string{
		`CREATE TABLE lottery_cards (
			id INTEGER PRIMARY KEY AUTOINCREMENT,
			prize_id INTEGER NOT NULL,
			code TEXT NOT NULL UNIQUE,
			used_by INTEGER NOT NULL DEFAULT 0,
			used_at TEXT NOT NULL DEFAULT '',
			created_at TEXT NOT NULL
		)`,
		`INSERT INTO lottery_cards(prize_id, code, created_at) VALUES (7,'OLD-CODE','2026-01-01 00:00:00')`,
	}
	for _, q := range legacy {
		if _, err := st.DB.Exec(q); err != nil {
			t.Fatalf("seed legacy: %v", err)
		}
	}

	s := New(st)
	s.lotteryInit()
	s.lotteryInit() // 幂等

	var name, project, note string
	if err := st.DB.QueryRow(
		`SELECT name, project, note FROM lottery_cards WHERE code = 'OLD-CODE'`,
	).Scan(&name, &project, &note); err != nil {
		t.Fatalf("老卡密读不到: %v", err)
	}
	if name != "" || project != "" || note != "" {
		t.Fatalf("新列默认值 = %q/%q/%q, 期望空串", name, project, note)
	}

	// 发奖时老卡密用奖品名兜底。
	if got := lotteryCardName(lotteryCard{Code: "OLD-CODE"}, lotteryPrize{Name: "破晓天卡"}); got != "破晓天卡" {
		t.Fatalf("兜底名称 = %q", got)
	}
	if got := lotteryCardName(lotteryCard{Code: "X", Name: "周卡"}, lotteryPrize{Name: "破晓天卡"}); got != "周卡" {
		t.Fatalf("卡密自带名称 = %q", got)
	}

	for _, col := range []struct{ table, name string }{
		{"lottery_cards", "name"},
		{"lottery_cards", "project"},
		{"lottery_cards", "note"},
		{"lottery_logs", "card_name"},
		{"lottery_logs", "card_content"},
	} {
		var n int
		if err := st.DB.QueryRow(
			`SELECT COUNT(*) FROM pragma_table_info(?) WHERE name = ?`, col.table, col.name,
		).Scan(&n); err != nil {
			t.Fatal(err)
		}
		if n != 1 {
			t.Fatalf("%s.%s 没有加上", col.table, col.name)
		}
	}
}
