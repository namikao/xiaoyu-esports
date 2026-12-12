package api

// 与 Python 版 backend/lottery_api.py 的 LOTTERY_SCHEMA 逐字一致：
// 线上 211.db 与 Python 后端共用同一份库，列名/顺序/默认值都不能改。
const lotterySchema = `
CREATE TABLE IF NOT EXISTS lottery_prizes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    mode TEXT NOT NULL DEFAULT 'free',
    name TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    weight INTEGER NOT NULL DEFAULT 10,
    enabled INTEGER NOT NULL DEFAULT 1,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS lottery_cards (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    prize_id INTEGER NOT NULL,
    code TEXT NOT NULL UNIQUE,
    used_by INTEGER NOT NULL DEFAULT 0,
    used_at TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cards_prize ON lottery_cards(prize_id, used_by);
CREATE TABLE IF NOT EXISTS lottery_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    mode TEXT NOT NULL,
    prize_name TEXT NOT NULL DEFAULT '',
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    cost INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_lottery_logs ON lottery_logs(user_id, id);
CREATE TABLE IF NOT EXISTS lottery_redeem_codes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code TEXT NOT NULL UNIQUE,
    kind TEXT NOT NULL,
    value INTEGER NOT NULL,
    batch TEXT NOT NULL DEFAULT '',
    used_by INTEGER NOT NULL DEFAULT 0,
    used_at TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_redeem_code ON lottery_redeem_codes(code, used_by);
`

// 与 Python 版 BOX_SCHEMA 逐字一致。
const boxSchema = `
CREATE TABLE IF NOT EXISTS box_rounds (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    total INTEGER NOT NULL DEFAULT 0,
    hidden INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS box_slots (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    round_id INTEGER NOT NULL,
    no INTEGER NOT NULL,
    prize_id INTEGER NOT NULL DEFAULT 0,
    prize_name TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'none',
    value INTEGER NOT NULL DEFAULT 0,
    opened INTEGER NOT NULL DEFAULT 0,
    by_user INTEGER NOT NULL DEFAULT 0,
    opened_at TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS idx_box_slots ON box_slots(round_id, no);
`

type defaultPrize struct {
	Mode   string
	Name   string
	Kind   string
	Value  int64
	Weight int64
}

// 与 Python 版 LOTTERY_DEFAULT_PRIZES 一致（顺序也是权重抽奖时的展示顺序）。
var lotteryDefaultPrizes = []defaultPrize{
	{"free", "谢谢参与", "none", 0, 40},
	{"free", "5 积分", "points", 5, 25},
	{"free", "10 积分", "points", 10, 15},
	{"free", "20 积分", "points", 20, 9},
	{"free", "1 张抽奖券", "tickets", 1, 6},
	{"free", "50 积分", "points", 50, 4},
	{"free", "100 积分", "points", 100, 1},
	{"paid", "谢谢参与", "none", 0, 26},
	{"paid", "10 积分", "points", 10, 22},
	{"paid", "1 张抽奖券", "tickets", 1, 18},
	{"paid", "50 积分", "points", 50, 14},
	{"paid", "5 张抽奖券", "tickets", 5, 9},
	{"paid", "200 积分", "points", 200, 7},
	{"paid", "实物周边", "physical", 0, 4},
	{"scratch", "谢谢参与", "none", 0, 20},
	{"scratch", "5 积分", "points", 5, 25},
	{"scratch", "10 积分", "points", 10, 20},
	{"scratch", "20 积分", "points", 20, 12},
	{"scratch", "1 张抽奖券", "tickets", 1, 10},
	{"scratch", "50 积分", "points", 50, 8},
	{"scratch", "100 积分", "points", 100, 4},
	{"scratch", "实物周边", "physical", 0, 1},
	{"box", "谢谢参与", "none", 0, 18},
	{"box", "10 积分", "points", 10, 22},
	{"box", "20 积分", "points", 20, 18},
	{"box", "50 积分", "points", 50, 14},
	{"box", "1 张抽奖券", "tickets", 1, 12},
	{"box", "100 积分", "points", 100, 8},
	{"box", "3 张抽奖券", "tickets", 3, 6},
	{"box", "实物周边", "physical", 0, 2},
}

// app_config 的默认值，Python 用 INSERT OR IGNORE 写入。
var lotteryDefaultConfig = [][2]string{
	{"lottery_free_cost", "20"},
	{"lottery_paid_cost", "1"},
	{"lottery_checkin_points", "10"},
	{"lottery_scratch_cost", "1"},
	{"lottery_scratch_free_daily", "1"},
	{"lottery_box_cost", "1"},
	{"lottery_box_size", "12"},
	// 1 张抽奖券抵多少积分：收费盘 / 刮刮乐 / 盲盒可以让用户选用券还是用积分。
	{"lottery_points_per_ticket", "1000"},
	// 十连抽：默认关闭，后台开了才显示；lottery_ten_cost 是十次总共扣多少张券。
	{"lottery_ten_enabled", "0"},
	{"lottery_ten_cost", "10"},
}
