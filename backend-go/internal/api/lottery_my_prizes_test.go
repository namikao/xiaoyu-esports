package api

import (
	"encoding/json"
	"net/http/httptest"
	"path/filepath"
	"testing"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

// 中奖记录只回本人、倒序、带卡密正文；「谢谢参与」不算中奖。
func TestLotteryMyPrizes(t *testing.T) {
	st, err := db.Open(filepath.Join(t.TempDir(), "test.db"))
	if err != nil {
		t.Fatalf("open: %v", err)
	}
	defer st.DB.Close()
	s := New(st)
	s.lotteryInit()

	var uid int64
	for i, email := range []string{"1@qq.com", "2@qq.com"} {
		res, err := st.DB.Exec(
			`INSERT INTO users(email, pwd_hash, nick, created_at) VALUES (?,?,?,'2026-01-01 00:00:00')`,
			email, "x", email,
		)
		if err != nil {
			t.Fatalf("seed user: %v", err)
		}
		id, _ := res.LastInsertId()
		if i == 0 {
			uid = id
		}
		if _, err := st.DB.Exec(
			`INSERT INTO user_tokens(token, user_id, created_at) VALUES (?,?,'2026-01-01 00:00:00')`,
			"tok"+email, id,
		); err != nil {
			t.Fatalf("seed token: %v", err)
		}
	}

	for _, l := range []struct {
		userID                    int64
		prizeName, kind           string
		cardName, cardContent, at string
	}{
		{uid, "谢谢参与", "none", "", "", "2026-01-01 10:00:00"},
		{uid, "破晓天卡", "card", "破晓天卡", "CARD-AAA", "2026-01-02 10:00:00"},
		{uid, "5 积分", "points", "", "", "2026-01-03 10:00:00"},
		{uid + 1, "别人中的", "card", "周卡", "CARD-BBB", "2026-01-04 10:00:00"},
	} {
		if _, err := st.DB.Exec(
			`INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, card_name, card_content, created_at)`+
				` VALUES (?,?,?,?,0,0,?,?,?)`,
			l.userID, "free", l.prizeName, l.kind, l.cardName, l.cardContent, l.at,
		); err != nil {
			t.Fatalf("seed log: %v", err)
		}
	}

	rec := httptest.NewRecorder()
	req := httptest.NewRequest("GET", "/api/v1/lottery/my-prizes", nil)
	req.Header.Set("Authorization", "Bearer tok1@qq.com")
	s.lotteryUserHandler(s.lotteryMyPrizes)(rec, req)
	if rec.Code != 200 {
		t.Fatalf("status = %d, body = %s", rec.Code, rec.Body.String())
	}
	var out struct {
		Items []struct {
			PrizeName   string `json:"prize_name"`
			Kind        string `json:"kind"`
			CardName    string `json:"card_name"`
			CardContent string `json:"card_content"`
		} `json:"items"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &out); err != nil {
		t.Fatalf("decode: %v", err)
	}
	if len(out.Items) != 2 {
		t.Fatalf("条数 = %d, 期望 2（不含 none / 别人的）: %+v", len(out.Items), out.Items)
	}
	if out.Items[0].Kind != "points" || out.Items[1].CardContent != "CARD-AAA" {
		t.Fatalf("顺序或卡密不对: %+v", out.Items)
	}
}
