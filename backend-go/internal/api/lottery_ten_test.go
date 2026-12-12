package api

import (
	"net/http/httptest"
	"path/filepath"
	"strings"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 十连抽：一次扣 10 次的钱、连发 10 次；任何一次失败都不扣费、不发奖。
func TestLotteryDrawTen(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.lotteryInit()

	res, err := st.DB.Exec(
		`INSERT INTO users(email, pwd_hash, nick, created_at, tickets) VALUES ('1@qq.com','x','t','2026-01-01 00:00:00',0)`)
	if err != nil {
		t.Fatalf("seed user: %v", err)
	}
	uid, _ := res.LastInsertId()
	if _, err := st.DB.Exec(
		`INSERT INTO user_tokens(token, user_id, created_at) VALUES ('tok',?,'2026-01-01 00:00:00')`, uid); err != nil {
		t.Fatalf("seed token: %v", err)
	}

	// 付费盘只留「10 积分」，避免随机性影响断言。
	if _, err := st.DB.Exec(`DELETE FROM lottery_prizes`); err != nil {
		t.Fatalf("reset prizes: %v", err)
	}
	if _, err := st.DB.Exec(
		`INSERT INTO lottery_prizes(mode,name,kind,value,weight,enabled,sort_order,created_at,updated_at)` +
			` VALUES ('paid','10 积分','points',10,100,1,0,'2026-01-01 00:00:00','2026-01-01 00:00:00')`); err != nil {
		t.Fatalf("seed prize: %v", err)
	}

	setTickets := func(n int64) {
		if _, err := st.DB.Exec(`UPDATE users SET tickets = ? WHERE id = ?`, n, uid); err != nil {
			t.Fatalf("set tickets: %v", err)
		}
	}
	balance := func() int64 {
		var n int64
		if err := st.DB.QueryRow(`SELECT tickets FROM users WHERE id = ?`, uid).Scan(&n); err != nil {
			t.Fatalf("balance: %v", err)
		}
		return n
	}
	logCount := func() int {
		var n int
		if err := st.DB.QueryRow(`SELECT COUNT(*) FROM lottery_logs WHERE user_id = ?`, uid).Scan(&n); err != nil {
			t.Fatalf("logs: %v", err)
		}
		return n
	}
	draw := func(pay string) *httptest.ResponseRecorder {
		req := httptest.NewRequest("POST", "/api/v1/lottery/draw-ten",
			strings.NewReader(`{"mode":"paid","pay":"`+pay+`"}`))
		req.Header.Set("Authorization", "Bearer tok")
		req.Header.Set("Content-Type", "application/json")
		rec := httptest.NewRecorder()
		s.lotteryDrawTen(rec, req, lotteryUser{ID: uid})
		return rec
	}

	// 1. 后台没开 → 403，不扣费。
	setTickets(50)
	if rec := draw("ticket"); rec.Code != 403 {
		t.Fatalf("未开启应 403，得到 %d %s", rec.Code, rec.Body.String())
	}
	if balance() != 50 {
		t.Fatalf("未开启时不该扣费，余额 %d", balance())
	}

	if _, err := st.DB.Exec(`UPDATE app_config SET v='1' WHERE k='lottery_ten_enabled'`); err != nil {
		t.Fatalf("enable: %v", err)
	}

	// 2. 券不够 → 400，不扣费、不写日志。
	setTickets(9)
	if rec := draw("ticket"); rec.Code != 400 {
		t.Fatalf("券不够应 400，得到 %d %s", rec.Code, rec.Body.String())
	}
	if balance() != 9 || logCount() != 0 {
		t.Fatalf("失败后余额 %d、日志 %d", balance(), logCount())
	}

	// 3. 正常十连：扣 10 张、10 条记录、10 次发奖。
	setTickets(50)
	rec := draw("ticket")
	if rec.Code != 200 {
		t.Fatalf("十连应 200，得到 %d %s", rec.Code, rec.Body.String())
	}
	if balance() != 40 {
		t.Fatalf("应扣 10 张券，余额 %d", balance())
	}
	if n := logCount(); n != 10 {
		t.Fatalf("应写 10 条记录，实际 %d", n)
	}
	var points int64
	if err := st.DB.QueryRow(`SELECT points FROM users WHERE id = ?`, uid).Scan(&points); err != nil {
		t.Fatalf("points: %v", err)
	}
	if points != 100 {
		t.Fatalf("10 次 × 10 积分应到账 100，实际 %d", points)
	}
	if !strings.Contains(rec.Body.String(), `"items"`) {
		t.Fatalf("响应里应有 items: %s", rec.Body.String())
	}

	// 4. 中途失败整体回滚：把日志表改名，第一条 insert 就失败。
	setTickets(50)
	base := logCount()
	if _, err := st.DB.Exec(`ALTER TABLE lottery_logs RENAME TO lottery_logs_bak`); err != nil {
		t.Fatalf("rename: %v", err)
	}
	rec = draw("ticket")
	if rec.Code == 200 {
		t.Fatalf("写日志失败时不该成功: %s", rec.Body.String())
	}
	if balance() != 50 {
		t.Fatalf("中途失败应回滚，券余额 %d", balance())
	}
	var n int
	if err := st.DB.QueryRow(`SELECT COUNT(*) FROM lottery_logs_bak WHERE user_id = ?`, uid).Scan(&n); err != nil {
		t.Fatalf("count bak: %v", err)
	}
	if n != base {
		t.Fatalf("回滚后不该多出记录，期望 %d 实际 %d", base, n)
	}
	if _, err := st.DB.Exec(`ALTER TABLE lottery_logs_bak RENAME TO lottery_logs`); err != nil {
		t.Fatalf("restore: %v", err)
	}
}
