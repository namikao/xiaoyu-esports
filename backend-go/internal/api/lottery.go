package api

// 抽奖模块：转盘 / 刮刮乐 / 潮玩盲盒 / 兑换码 + 后台管理。
// 1:1 移植自 Python 版 backend/lottery_api.py，数据表与线上 211.db 共用，
// 所以建表 SQL、字段名、时间格式都必须和 Python 完全一致。

import (
	"crypto/rand"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log"
	"math/big"
	"net/http"
	"strconv"
	"strings"
	"time"
	"unicode"
)

// ---------------------------------------------------------------- 注册路由

// registerLottery 建表 + 注册抽奖相关路由；由 Routes() 调用。
func (s *Server) registerLottery(m *http.ServeMux) {
	s.lotteryInit()

	m.HandleFunc("GET /api/v1/lottery", s.lotteryUserHandler(s.lotteryInfo))
	m.HandleFunc("POST /api/v1/lottery/checkin", s.lotteryUserHandler(s.lotteryCheckin))
	m.HandleFunc("POST /api/v1/lottery/draw", s.lotteryUserHandler(s.lotteryDraw))
	m.HandleFunc("POST /api/v1/lottery/draw-ten", s.lotteryUserHandler(s.lotteryDrawTen))
	m.HandleFunc("POST /api/v1/lottery/scratch", s.lotteryUserHandler(s.lotteryScratch))
	m.HandleFunc("GET /api/v1/box", s.lotteryUserHandler(s.lotteryBoxInfo))
	m.HandleFunc("POST /api/v1/box/open", s.lotteryUserHandler(s.lotteryBoxOpen))
	m.HandleFunc("POST /api/v1/lottery/redeem", s.lotteryUserHandler(s.lotteryRedeem))
	m.HandleFunc("GET /api/v1/lottery/my-prizes", s.lotteryUserHandler(s.lotteryMyPrizes))

	m.HandleFunc("GET /api/admin/lottery/prizes", s.requireAdmin(s.adminLotteryPrizes))
	m.HandleFunc("GET /api/admin/lottery/pools", s.requireAdmin(s.adminLotteryPools))
	m.HandleFunc("POST /api/admin/lottery/prizes", s.requireAdmin(s.adminLotteryAddPrize))
	m.HandleFunc("PUT /api/admin/lottery/prizes/{prize_id}", s.requireAdmin(s.adminLotteryUpdatePrize))
	m.HandleFunc("DELETE /api/admin/lottery/prizes/{prize_id}", s.requireAdmin(s.adminLotteryDelPrize))
	m.HandleFunc("GET /api/admin/lottery/cards", s.requireAdmin(s.adminLotteryCards))
	m.HandleFunc("GET /api/admin/lottery/cards/projects", s.requireAdmin(s.adminLotteryCardProjects))
	m.HandleFunc("GET /api/admin/lottery/cards/export", s.requireAdmin(s.adminLotteryExportCards))
	m.HandleFunc("POST /api/admin/lottery/cards", s.requireAdmin(s.adminLotteryImportCards))
	m.HandleFunc("POST /api/admin/lottery/cards/batch-delete", s.requireAdmin(s.adminLotteryBatchDelCards))
	m.HandleFunc("POST /api/admin/lottery/cards/batch-move", s.requireAdmin(s.adminLotteryBatchMoveCards))
	m.HandleFunc("POST /api/admin/lottery/cards/clear-used", s.requireAdmin(s.adminLotteryClearUsedCards))
	m.HandleFunc("PATCH /api/admin/lottery/cards/{card_id}", s.requireAdmin(s.adminLotteryUpdateCard))
	m.HandleFunc("DELETE /api/admin/lottery/cards/{card_id}", s.requireAdmin(s.adminLotteryDelCard))
	m.HandleFunc("DELETE /api/admin/lottery/cards", s.requireAdmin(s.adminLotteryClearCards))
	m.HandleFunc("POST /api/admin/lottery/grant", s.requireAdmin(s.adminLotteryGrant))
	m.HandleFunc("GET /api/admin/lottery/logs", s.requireAdmin(s.adminLotteryLogs))
	m.HandleFunc("POST /api/admin/lottery/redeems", s.requireAdmin(s.adminLotteryGenRedeems))
	m.HandleFunc("GET /api/admin/lottery/redeems", s.requireAdmin(s.adminLotteryListRedeems))
}

// ---------------------------------------------------------------- 建表

func (s *Server) lotteryInit() {
	if _, err := s.Store.DB.Exec(lotterySchema); err != nil {
		log.Printf("lottery schema: %v", err)
	}
	// users 上的抽奖字段（老库补列，和 Python 的 ALTER 一致）。
	for _, c := range [][3]string{
		{"users", "points", "ALTER TABLE users ADD COLUMN points INTEGER NOT NULL DEFAULT 0"},
		{"users", "tickets", "ALTER TABLE users ADD COLUMN tickets INTEGER NOT NULL DEFAULT 0"},
		{"users", "last_checkin", "ALTER TABLE users ADD COLUMN last_checkin TEXT NOT NULL DEFAULT ''"},
		{"users", "last_scratch_free", "ALTER TABLE users ADD COLUMN last_scratch_free TEXT NOT NULL DEFAULT ''"},
	} {
		s.lotteryEnsureColumn(c[0], c[1], c[2])
	}
	s.lotteryEnsureColumn("lottery_prizes", "is_hidden",
		"ALTER TABLE lottery_prizes ADD COLUMN is_hidden INTEGER NOT NULL DEFAULT 0")
	// 卡密池绑定：奖品只记池名 + 项目，卡密内容统一在「卡密管理」导入。
	// 老奖品这两列为空，继续走下面的 prize_id 绑定。
	s.lotteryEnsureColumn("lottery_prizes", "pool_name",
		"ALTER TABLE lottery_prizes ADD COLUMN pool_name TEXT NOT NULL DEFAULT ''")
	s.lotteryEnsureColumn("lottery_prizes", "pool_project",
		"ALTER TABLE lottery_prizes ADD COLUMN pool_project TEXT NOT NULL DEFAULT ''")
	// 卡密自定义：名称 / 项目（分类）/ 备注；抽奖记录里留一份卡密名称。
	// 老行 name/project 为空，发奖时用奖品名兜底。
	s.lotteryEnsureColumn("lottery_cards", "name",
		"ALTER TABLE lottery_cards ADD COLUMN name TEXT NOT NULL DEFAULT ''")
	s.lotteryEnsureColumn("lottery_cards", "project",
		"ALTER TABLE lottery_cards ADD COLUMN project TEXT NOT NULL DEFAULT ''")
	s.lotteryEnsureColumn("lottery_cards", "note",
		"ALTER TABLE lottery_cards ADD COLUMN note TEXT NOT NULL DEFAULT ''")
	s.lotteryEnsureColumn("lottery_logs", "card_name",
		"ALTER TABLE lottery_logs ADD COLUMN card_name TEXT NOT NULL DEFAULT ''")
	// 中奖记录要能回看卡密正文；老记录这列为空（当时没存）。
	s.lotteryEnsureColumn("lottery_logs", "card_content",
		"ALTER TABLE lottery_logs ADD COLUMN card_content TEXT NOT NULL DEFAULT ''")

	// 空库补默认奖品；老库只有转盘池时再补刮刮乐 / 盲盒池。
	if s.lotteryCount(s.Store.DB, `SELECT COUNT(*) FROM lottery_prizes`) == 0 {
		s.lotterySeedPrizes("")
	}
	if s.lotteryCount(s.Store.DB, `SELECT COUNT(*) FROM lottery_prizes WHERE mode = 'box'`) == 0 {
		s.lotterySeedPrizes("box")
	}
	if s.lotteryCount(s.Store.DB, `SELECT COUNT(*) FROM lottery_prizes WHERE mode = 'scratch'`) == 0 {
		s.lotterySeedPrizes("scratch")
	}
	for _, kv := range lotteryDefaultConfig {
		if _, err := s.Store.DB.Exec(
			`INSERT OR IGNORE INTO app_config(k, v, updated_at) VALUES (?,?,?)`, kv[0], kv[1], lotteryNow(),
		); err != nil {
			log.Printf("lottery config %s: %v", kv[0], err)
		}
	}

	if _, err := s.Store.DB.Exec(boxSchema); err != nil {
		log.Printf("box schema: %v", err)
	}
	s.lotteryEnsureColumn("box_slots", "prize_id",
		"ALTER TABLE box_slots ADD COLUMN prize_id INTEGER NOT NULL DEFAULT 0")
}

func (s *Server) lotteryEnsureColumn(table, column, ddl string) {
	rows, err := s.Store.DB.Query(`PRAGMA table_info(` + table + `)`)
	if err != nil {
		log.Printf("lottery table_info %s: %v", table, err)
		return
	}
	found := false
	for rows.Next() {
		var cid, notNull, pk int
		var name, typ string
		var dflt sql.NullString
		if err := rows.Scan(&cid, &name, &typ, &notNull, &dflt, &pk); err != nil {
			break
		}
		if name == column {
			found = true
		}
	}
	rows.Close()
	if found {
		return // 列已存在
	}
	if _, err := s.Store.DB.Exec(ddl); err != nil {
		log.Printf("lottery alter %s.%s: %v", table, column, err)
	}
}

// lotterySeedPrizes 写默认奖品；mode 为空表示写全部，否则只写该 mode。
func (s *Server) lotterySeedPrizes(mode string) {
	t := lotteryNow()
	for _, p := range lotteryDefaultPrizes {
		if mode != "" && p.Mode != mode {
			continue
		}
		if _, err := s.Store.DB.Exec(
			`INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled, sort_order, created_at, updated_at)`+
				` VALUES (?,?,?,?,?,1,0,?,?)`,
			p.Mode, p.Name, p.Kind, p.Value, p.Weight, t, t,
		); err != nil {
			log.Printf("lottery seed prize %s: %v", p.Name, err)
		}
	}
}

// ---------------------------------------------------------------- 身份（user_tokens）

type lotteryUser struct {
	ID    int64
	Email string
	Nick  string
}

// lotteryUserHandler 用 Authorization: Bearer <token> 查 user_tokens，等价 Python 的 require_user。
func (s *Server) lotteryUserHandler(fn func(http.ResponseWriter, *http.Request, lotteryUser)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		u, ok := s.lotteryCurrentUser(r)
		if !ok {
			fail(w, http.StatusUnauthorized, "请先登录")
			return
		}
		fn(w, r, u)
	}
}

func (s *Server) lotteryCurrentUser(r *http.Request) (lotteryUser, bool) {
	auth := strings.TrimSpace(r.Header.Get("Authorization"))
	if auth == "" {
		return lotteryUser{}, false
	}
	token := auth
	if parts := strings.SplitN(auth, " ", 2); len(parts) == 2 && strings.EqualFold(parts[0], "Bearer") {
		token = strings.TrimSpace(parts[1])
	}
	var u lotteryUser
	err := s.Store.DB.QueryRow(
		`SELECT u.id, u.email, u.nick FROM user_tokens t JOIN users u ON u.id = t.user_id WHERE t.token = ?`,
		token,
	).Scan(&u.ID, &u.Email, &u.Nick)
	if err != nil {
		return lotteryUser{}, false
	}
	return u, true
}

// ---------------------------------------------------------------- 通用小工具

// lotteryQ 让同一段代码既能跑在 *sql.DB 上，也能跑在事务里。
// MaxOpenConns(1)：事务里必须用 tx，用 s.Store.DB 会死锁。
type lotteryQ interface {
	Exec(query string, args ...any) (sql.Result, error)
	Query(query string, args ...any) (*sql.Rows, error)
	QueryRow(query string, args ...any) *sql.Row
}

type lotteryHTTPError struct {
	code int
	msg  string
}

func (e *lotteryHTTPError) Error() string { return e.msg }

func lotteryErrorf(code int, format string, args ...any) error {
	return &lotteryHTTPError{code: code, msg: fmt.Sprintf(format, args...)}
}

// lotteryReplyErr 写回错误；返回 true 表示无错误。
func lotteryReplyErr(w http.ResponseWriter, err error) bool {
	if err == nil {
		return true
	}
	var he *lotteryHTTPError
	if errors.As(err, &he) {
		fail(w, he.code, he.msg)
		return false
	}
	fail(w, http.StatusInternalServerError, "服务器错误")
	return false
}

// lotteryNow 与 Python 的 now_iso() 同格式（"%Y-%m-%d %H:%M:%S"），
// 因为跨后端共用 211.db，也用于 winners 的 24 小时截止时间比较。
func lotteryNow() string {
	return time.Now().In(cnTZ).Format("2006-01-02 15:04:05")
}

func lotteryToday() string {
	return time.Now().In(cnTZ).Format("2006-01-02")
}

func (s *Server) lotteryTx(fn func(tx *sql.Tx) error) error {
	tx, err := s.Store.DB.Begin()
	if err != nil {
		return err
	}
	defer func() { _ = tx.Rollback() }()
	if err := fn(tx); err != nil {
		return err
	}
	return tx.Commit()
}

func (s *Server) lotteryCfgInt(q lotteryQ, key string, def int) int {
	var v string
	if err := q.QueryRow(`SELECT v FROM app_config WHERE k = ?`, key).Scan(&v); err != nil {
		return def
	}
	n, err := strconv.Atoi(strings.TrimSpace(v))
	if err != nil {
		return def
	}
	return n
}

// lotteryPointsPerTicket 1 张券抵多少积分；配置非法（<=0 / 非数字）时回落 1000，
// 避免出现负积分或除零。
func (s *Server) lotteryPointsPerTicket(q lotteryQ) int64 {
	n := int64(s.lotteryCfgInt(q, "lottery_points_per_ticket", 1000))
	if n <= 0 {
		return 1000
	}
	return n
}

// spendTicketsOrPoints 统一扣费：pay=points 按 points_per_ticket 折算积分，其它（ticket / 空）扣券。
// 返回实际扣掉的积分和券；两个都没扣成时返回带「另一种支付方式还差多少」的提示。
func (s *Server) spendTicketsOrPoints(tx *sql.Tx, userID int64, tickets int64, pay string) (pointsSpent, ticketsSpent int64, err error) {
	rate := s.lotteryPointsPerTicket(tx)
	var curPoints, curTickets int64
	if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, userID).
		Scan(&curPoints, &curTickets); err != nil {
		return 0, 0, err
	}

	if pay == "points" {
		need := tickets * rate
		res, err := tx.Exec(`UPDATE users SET points = points - ? WHERE id = ? AND points >= ?`, need, userID, need)
		if err != nil {
			return 0, 0, err
		}
		if n, _ := res.RowsAffected(); n == 0 {
			msg := fmt.Sprintf("积分不够，还差 %d 分（1 张券 = %d 积分）", need-curPoints, rate)
			if curTickets >= tickets {
				msg += "，可以改用抽奖券"
			} else {
				msg += fmt.Sprintf("，用券也还差 %d 张", tickets-curTickets)
			}
			return 0, 0, lotteryErrorf(http.StatusBadRequest, "%s", msg)
		}
		return need, 0, nil
	}

	res, err := tx.Exec(`UPDATE users SET tickets = tickets - ? WHERE id = ? AND tickets >= ?`, tickets, userID, tickets)
	if err != nil {
		return 0, 0, err
	}
	if n, _ := res.RowsAffected(); n == 0 {
		needPoints := tickets * rate
		msg := fmt.Sprintf("抽奖券不够，还差 %d 张（可用积分抵）", tickets-curTickets)
		if curPoints >= needPoints {
			msg += fmt.Sprintf("，改用积分需要 %d 分", needPoints)
		} else {
			msg += fmt.Sprintf("，用积分也还差 %d 分", needPoints-curPoints)
		}
		return 0, 0, lotteryErrorf(http.StatusBadRequest, "%s", msg)
	}
	return 0, tickets, nil
}

func (s *Server) lotteryCount(q lotteryQ, query string, args ...any) int64 {
	var n int64
	if err := q.QueryRow(query, args...).Scan(&n); err != nil {
		return 0
	}
	return n
}

// lotteryDecode 解 JSON body；空 body 视为全默认值（Python 会回 422，见差异说明）。
func lotteryDecode(r *http.Request, v any) error {
	dec := json.NewDecoder(r.Body)
	if err := dec.Decode(v); err != nil && !errors.Is(err, io.EOF) {
		return err
	}
	return nil
}

// lotteryFlexBool 兼容 true/false 与 1/0：控制台列表取回的是 1/0，编辑时原样回传。
type lotteryFlexBool bool

func (b *lotteryFlexBool) UnmarshalJSON(data []byte) error {
	switch strings.TrimSpace(string(data)) {
	case "true", "1", `"true"`, `"1"`:
		*b = true
	case "false", "0", "null", `"false"`, `"0"`, `""`:
		*b = false
	default:
		return fmt.Errorf("无效的布尔值: %s", string(data))
	}
	return nil
}

// lotteryStripSpace 等价 Python 的 re.sub(r"[\s\u3000]+", "", s)。
func lotteryStripSpace(s string) string {
	return strings.Map(func(r rune) rune {
		if unicode.IsSpace(r) {
			return -1
		}
		return r
	}, s)
}

// ---------------------------------------------------------------- 奖品 / 抽奖池

type lotteryPrize struct {
	ID          int64
	Mode        string
	Name        string
	Kind        string
	Value       int64
	Weight      int64
	Enabled     int64
	SortOrder   int64
	IsHidden    int64
	CreatedAt   string
	UpdatedAt   string
	PoolName    string
	PoolProject string
}

const lotteryPrizeCols = `id, mode, name, kind, value, weight, enabled, sort_order, is_hidden, created_at, updated_at, pool_name, pool_project`

func lotteryScanPrize(scan func(...any) error) (lotteryPrize, error) {
	var p lotteryPrize
	err := scan(&p.ID, &p.Mode, &p.Name, &p.Kind, &p.Value, &p.Weight,
		&p.Enabled, &p.SortOrder, &p.IsHidden, &p.CreatedAt, &p.UpdatedAt,
		&p.PoolName, &p.PoolProject)
	return p, err
}

// lotteryPrizes 按 Python 的排序取某 mode 的奖品；enabledOnly 为 true 时只取启用的。
func lotteryPrizes(q lotteryQ, mode string, enabledOnly bool) ([]lotteryPrize, error) {
	query := `SELECT ` + lotteryPrizeCols + ` FROM lottery_prizes WHERE mode = ?`
	if enabledOnly {
		query += ` AND enabled = 1`
	}
	query += ` ORDER BY sort_order ASC, id ASC`
	rows, err := q.Query(query, mode)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []lotteryPrize
	for rows.Next() {
		p, err := lotteryScanPrize(rows.Scan)
		if err != nil {
			return nil, err
		}
		out = append(out, p)
	}
	return out, rows.Err()
}

// lotteryPrizeItems 转成前端用的 {id,name,kind,value}（转盘/刮刮乐展示项）。
func lotteryPrizeItems(prizes []lotteryPrize) []map[string]any {
	items := make([]map[string]any, 0, len(prizes))
	for _, p := range prizes {
		items = append(items, map[string]any{
			"id": p.ID, "name": p.Name, "kind": p.Kind, "value": p.Value,
		})
	}
	return items
}

func (s *Server) lotteryWheel(q lotteryQ, mode string) (map[string]any, error) {
	prizes, err := lotteryPrizes(q, mode, true)
	if err != nil {
		return nil, err
	}
	costKey, def := "lottery_paid_cost", 1
	if mode == "free" {
		costKey, def = "lottery_free_cost", 20
	}
	return map[string]any{
		"cost":  s.lotteryCfgInt(q, costKey, def),
		"items": lotteryPrizeItems(prizes),
	}, nil
}

// lotteryPickWeighted 按权重抽一个；权重下限 1，与 Python _pick_prize 一致。
func lotteryPickWeighted(prizes []lotteryPrize) (lotteryPrize, error) {
	total := 0
	for _, p := range prizes {
		w := int(p.Weight)
		if w < 1 {
			w = 1
		}
		total += w
	}
	hit := 0
	if total > 0 {
		n, err := rand.Int(rand.Reader, big.NewInt(int64(total)))
		if err != nil {
			return lotteryPrize{}, err
		}
		hit = int(n.Int64())
	}
	acc := 0
	for _, p := range prizes {
		w := int(p.Weight)
		if w < 1 {
			w = 1
		}
		acc += w
		if hit < acc {
			return p, nil
		}
	}
	return prizes[len(prizes)-1], nil
}

// lotteryCard 是发出去的那一条卡密；Name/Project 可能为空（老数据）。
type lotteryCard struct {
	Code    string
	Name    string
	Project string
}

// lotteryTakePool 从指定 (name, project) 池里原子取一条未用卡密。
func lotteryTakePool(tx *sql.Tx, name, project string, userID int64) (lotteryCard, error) {
	return lotteryTakeFirst(tx, userID,
		`SELECT id, code, name, project FROM lottery_cards WHERE name = ? AND project = ? AND used_by = 0 LIMIT 1`,
		name, project)
}

// lotteryTakeFirst 取一条未用卡密并标记已用；并发下被抢走就重试（最多 3 次）。
func lotteryTakeFirst(tx *sql.Tx, userID int64, query string, args ...any) (lotteryCard, error) {
	for i := 0; i < 3; i++ {
		var id int64
		var c lotteryCard
		err := tx.QueryRow(query, args...).Scan(&id, &c.Code, &c.Name, &c.Project)
		if errors.Is(err, sql.ErrNoRows) {
			return lotteryCard{}, nil
		}
		if err != nil {
			return lotteryCard{}, err
		}
		res, err := tx.Exec(
			`UPDATE lottery_cards SET used_by = ?, used_at = ? WHERE id = ? AND used_by = 0`,
			userID, lotteryNow(), id,
		)
		if err != nil {
			return lotteryCard{}, err
		}
		if n, _ := res.RowsAffected(); n == 1 {
			return c, nil
		}
	}
	return lotteryCard{}, nil
}

// lotteryTakeCard 原子取一条未用卡密：
//  1. 奖品绑了卡密池（pool_name 非空）→ 只从该池取，不跨池兜底；
//  2. 否则按老 prize_id 绑定取；
//  3. 再没有就取通用池（prize_id=0，控制台「卡密管理」里没有池名的老数据）。
func lotteryTakeCard(tx *sql.Tx, prize lotteryPrize, userID int64) (lotteryCard, error) {
	if strings.TrimSpace(prize.PoolName) != "" {
		return lotteryTakePool(tx, prize.PoolName, prize.PoolProject, userID)
	}
	c, err := lotteryTakeFirst(tx, userID,
		`SELECT id, code, name, project FROM lottery_cards WHERE prize_id = ? AND used_by = 0 LIMIT 1`, prize.ID)
	if err != nil || c.Code != "" || prize.ID == 0 {
		return c, err
	}
	return lotteryTakeFirst(tx, userID,
		`SELECT id, code, name, project FROM lottery_cards WHERE prize_id = 0 AND used_by = 0 LIMIT 1`)
}

// lotteryCardStock 奖品还有没有卡密可发，口径与 lotteryTakeCard 的取卡顺序一致。
func lotteryCardStock(q lotteryQ, p lotteryPrize) (bool, error) {
	count := func(query string, args ...any) (int64, error) {
		var n int64
		err := q.QueryRow(query, args...).Scan(&n)
		return n, err
	}
	if name := strings.TrimSpace(p.PoolName); name != "" {
		n, err := count(
			`SELECT COUNT(*) FROM lottery_cards WHERE name = ? AND project = ? AND used_by = 0`,
			name, strings.TrimSpace(p.PoolProject))
		return n > 0, err
	}
	if p.ID != 0 {
		n, err := count(`SELECT COUNT(*) FROM lottery_cards WHERE prize_id = ? AND used_by = 0`, p.ID)
		if err != nil || n > 0 {
			return n > 0, err
		}
	}
	n, err := count(`SELECT COUNT(*) FROM lottery_cards WHERE prize_id = 0 AND used_by = 0`)
	return n > 0, err
}

// lotteryDrawablePrizes 抽奖/开盒用的奖品池：剔掉卡密池已空的卡密奖品。
// 池空时抽中它只会被降级成「谢谢参与」，等于让用户白中一次、记录里也查不到。
func lotteryDrawablePrizes(q lotteryQ, mode string) ([]lotteryPrize, error) {
	prizes, err := lotteryPrizes(q, mode, true)
	if err != nil {
		return nil, err
	}
	out := make([]lotteryPrize, 0, len(prizes))
	for _, p := range prizes {
		if p.Kind == "card" {
			ok, err := lotteryCardStock(q, p)
			if err != nil {
				return nil, err
			}
			if !ok {
				continue
			}
		}
		out = append(out, p)
	}
	if len(out) == 0 {
		// 全是空池：退回原列表，别让整页玩法报「没配置奖品」
		return prizes, nil
	}
	return out, nil
}

// lotteryWonName 卡密被抢空时这次什么都没发，返回给用户的就不再是那个奖品名。
func lotteryWonName(prize lotteryPrize, kind string) string {
	if kind == "none" && prize.Kind == "card" {
		return "谢谢参与"
	}
	return prize.Name
}

// lotteryCardName 老卡密没名字时用奖品名兜底。
func lotteryCardName(c lotteryCard, prize lotteryPrize) string {
	if n := strings.TrimSpace(c.Name); n != "" {
		return n
	}
	return prize.Name
}

// lotteryLogCardName 只有真的发出卡密时才记卡密名。
func lotteryLogCardName(c lotteryCard, prize lotteryPrize, kind string) string {
	if kind != "card" || c.Code == "" {
		return ""
	}
	return lotteryCardName(c, prize)
}

func lotteryCardProject(c lotteryCard) string {
	return strings.TrimSpace(c.Project)
}

// lotteryMaskNick 等价 Python _mask_nick。
func lotteryMaskNick(nick, email string) string {
	n := strings.TrimSpace(nick)
	if n == "" {
		if i := strings.IndexByte(email, '@'); i >= 0 {
			n = email[:i]
		} else {
			n = email
		}
		n = strings.TrimSpace(n)
	}
	if n == "" {
		return "神秘人"
	}
	r := []rune(n)
	if len(r) <= 2 {
		return string(r[:1]) + "***"
	}
	return string(r[:2]) + "***"
}

// lotteryLastWinners 最近 24 小时中奖名单（限 12 条）。
func (s *Server) lotteryLastWinners(q lotteryQ) ([]map[string]any, error) {
	cutoff := time.Now().In(cnTZ).Add(-24 * time.Hour).Format("2006-01-02 15:04:05")
	rows, err := q.Query(
		`SELECT l.prize_name, l.kind, l.created_at, u.nick, u.email FROM lottery_logs l`+
			` JOIN users u ON u.id = l.user_id WHERE l.kind != 'none' AND l.created_at >= ?`+
			` ORDER BY l.id DESC LIMIT ?`,
		cutoff, 12,
	)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := make([]map[string]any, 0, 12)
	for rows.Next() {
		var prizeName, kind, createdAt, nick, email string
		if err := rows.Scan(&prizeName, &kind, &createdAt, &nick, &email); err != nil {
			return nil, err
		}
		out = append(out, map[string]any{
			"nick":       lotteryMaskNick(nick, email),
			"prize":      prizeName,
			"kind":       kind,
			"created_at": createdAt,
		})
	}
	return out, rows.Err()
}

// ---------------------------------------------------------------- 转盘信息

func (s *Server) lotteryInfo(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	db := s.Store.DB
	today := lotteryToday()
	var points, tickets int64
	var lastCheckin, lastScratch string
	if err := db.QueryRow(
		`SELECT points, tickets, last_checkin, last_scratch_free FROM users WHERE id = ?`, u.ID,
	).Scan(&points, &tickets, &lastCheckin, &lastScratch); err != nil {
		fail(w, http.StatusInternalServerError, "用户不存在")
		return
	}

	free, err := s.lotteryWheel(db, "free")
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取奖品失败")
		return
	}
	paid, err := s.lotteryWheel(db, "paid")
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取奖品失败")
		return
	}

	recentRows, err := db.Query(
		`SELECT prize_name, created_at FROM lottery_logs WHERE user_id = ?`+
			` AND kind != 'none' ORDER BY id DESC LIMIT 5`, u.ID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取抽奖记录失败")
		return
	}
	recent := make([]map[string]any, 0, 5)
	for recentRows.Next() {
		var prizeName, createdAt string
		if err := recentRows.Scan(&prizeName, &createdAt); err != nil {
			recentRows.Close()
			fail(w, http.StatusInternalServerError, "读取抽奖记录失败")
			return
		}
		recent = append(recent, map[string]any{"prize_name": prizeName, "created_at": createdAt})
	}
	recentRows.Close()

	scratchPrizes, err := lotteryPrizes(db, "scratch", true)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取奖品失败")
		return
	}
	winners, err := s.lotteryLastWinners(db)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取中奖名单失败")
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok":                true,
		"points":            points,
		"tickets":           tickets,
		"can_checkin":       lastCheckin != today,
		"checkin_reward":    s.lotteryCfgInt(db, "lottery_checkin_points", 10),
		"points_per_ticket": s.lotteryPointsPerTicket(db),
		"free":              free,
		"paid":              paid,
		"scratch": map[string]any{
			"cost":           s.lotteryCfgInt(db, "lottery_scratch_cost", 1),
			"free_available": lastScratch != today && s.lotteryCfgInt(db, "lottery_scratch_free_daily", 1) > 0,
			"items":          lotteryPrizeItems(scratchPrizes),
		},
		"recent":  recent,
		"winners": winners,
	})
}

// ---------------------------------------------------------------- 中奖记录

// lotteryMyPrizes 当前用户的中奖记录（不含「谢谢参与」），新的在前。
func (s *Server) lotteryMyPrizes(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	rows, err := s.Store.DB.Query(
		`SELECT id, prize_name, kind, card_name, card_content, created_at FROM lottery_logs`+
			` WHERE user_id = ? AND kind != 'none' ORDER BY id DESC`, u.ID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取中奖记录失败")
		return
	}
	defer rows.Close()
	items := make([]map[string]any, 0, 16)
	for rows.Next() {
		var id int64
		var prizeName, kind, cardName, cardContent, createdAt string
		if err := rows.Scan(&id, &prizeName, &kind, &cardName, &cardContent, &createdAt); err != nil {
			fail(w, http.StatusInternalServerError, "读取中奖记录失败")
			return
		}
		items = append(items, map[string]any{
			"id": id, "prize_name": prizeName, "kind": kind,
			"card_name": cardName, "card_content": cardContent, "created_at": createdAt,
		})
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取中奖记录失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

// ---------------------------------------------------------------- 签到

func (s *Server) lotteryCheckin(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	today := lotteryToday()
	reward := s.lotteryCfgInt(s.Store.DB, "lottery_checkin_points", 10)
	var points int64
	err := s.lotteryTx(func(tx *sql.Tx) error {
		var lastCheckin string
		var cur int64
		if err := tx.QueryRow(`SELECT last_checkin, points FROM users WHERE id = ?`, u.ID).
			Scan(&lastCheckin, &cur); err != nil {
			return err
		}
		if lastCheckin == today {
			return lotteryErrorf(http.StatusConflict, "今天已经签过到了")
		}
		points = cur + int64(reward)
		_, err := tx.Exec(`UPDATE users SET points = ?, last_checkin = ? WHERE id = ?`, points, today, u.ID)
		return err
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "reward": reward, "points": points})
}

// ---------------------------------------------------------------- 转盘抽奖

func (s *Server) lotteryDraw(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var in struct {
		Mode string `json:"mode"`
		Pay  string `json:"pay"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	mode := "free"
	if in.Mode == "paid" {
		mode = "paid"
	}
	costKey, def := "lottery_paid_cost", 1
	if mode == "free" {
		costKey, def = "lottery_free_cost", 20
	}
	cost := s.lotteryCfgInt(s.Store.DB, costKey, def)
	t := lotteryNow()

	var out lotteryDrawOutcome
	var points, tickets int64
	var pointsSpent, ticketsSpent int64
	paidWith := "points"

	err := s.lotteryTx(func(tx *sql.Tx) error {
		var curPoints int64
		if err := tx.QueryRow(`SELECT points FROM users WHERE id = ?`, u.ID).
			Scan(&curPoints); err != nil {
			return err
		}
		if mode == "free" && curPoints < int64(cost) {
			return lotteryErrorf(http.StatusBadRequest, "积分不够，还差 %d 积分", int64(cost)-curPoints)
		}
		if mode == "paid" {
			// 收费盘：券 / 积分二选一，不传 pay 按扣券（老行为）。
			paidWith = "ticket"
			if in.Pay == "points" {
				paidWith = "points"
			}
			var e error
			pointsSpent, ticketsSpent, e = s.spendTicketsOrPoints(tx, u.ID, int64(cost), in.Pay)
			if e != nil {
				return e
			}
		}

		prizes, err := lotteryDrawablePrizes(tx, mode)
		if err != nil {
			return err
		}
		if len(prizes) == 0 {
			return lotteryErrorf(http.StatusBadRequest, "这个转盘还没配置奖品")
		}
		out, err = s.lotteryDrawOne(tx, u.ID, mode, prizes, int64(cost), t)
		if err != nil {
			return err
		}

		// 原子扣费：free 扣积分（并发下不会扣穿）；paid 已在上面的统一扣费里扣过。
		if mode == "free" {
			res, err := tx.Exec(`UPDATE users SET points = points - ? WHERE id = ? AND points >= ?`, cost, u.ID, cost)
			if err != nil {
				return err
			}
			if n, _ := res.RowsAffected(); n == 0 {
				return lotteryErrorf(http.StatusBadRequest, "余额不足")
			}
			pointsSpent = int64(cost)
		}

		return tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets)
	})
	if !lotteryReplyErr(w, err) {
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"prize": map[string]any{
			"id": out.PrizeID, "name": out.Name, "kind": out.Kind, "value": out.Value, "code": out.Code,
			"card_name": out.CardName, "card_content": out.Code,
			"project": out.Project,
		},
		"index":         out.Index,
		"points":        points,
		"tickets":       tickets,
		"paid_with":     paidWith,
		"points_spent":  pointsSpent,
		"tickets_spent": ticketsSpent,
	})
}

// lotteryDrawOutcome 单次抽奖的结果，一次 10 连抽就是一串它。
type lotteryDrawOutcome struct {
	PrizeID  int64
	Name     string
	Kind     string
	Value    int64
	Code     string
	CardName string
	Project  string
	Index    int64
}

// lotteryDrawOne 在事务里抽一次：选奖 → 发卡 / 加积分券 → 写一条日志。
// 扣费由调用方负责（单抽在 lotteryDraw，十连在 lotteryDrawTen），
// 这样十连里任何一次失败都能让整个事务回滚。
func (s *Server) lotteryDrawOne(tx *sql.Tx, uid int64, mode string, prizes []lotteryPrize, cost int64, t string) (lotteryDrawOutcome, error) {
	var out lotteryDrawOutcome
	picked, err := lotteryPickWeighted(prizes)
	if err != nil {
		return out, err
	}
	kind := picked.Kind
	if kind == "" {
		kind = "none"
	}
	value := picked.Value
	var card lotteryCard
	code := ""
	if kind == "card" {
		card, err = lotteryTakeCard(tx, picked, uid)
		if err != nil {
			return out, err
		}
		if card.Code == "" {
			kind, value = "none", 0
		}
		code = card.Code
	}
	switch kind {
	case "points":
		if _, err := tx.Exec(`UPDATE users SET points = points + ? WHERE id = ?`, value, uid); err != nil {
			return out, err
		}
	case "tickets":
		if _, err := tx.Exec(`UPDATE users SET tickets = tickets + ? WHERE id = ?`, value, uid); err != nil {
			return out, err
		}
	}
	if _, err := tx.Exec(
		`INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, card_name, card_content, created_at)`+
			` VALUES (?,?,?,?,?,?,?,?,?)`,
		uid, mode, lotteryWonName(picked, kind), kind, value, cost, lotteryLogCardName(card, picked, kind), code, t,
	); err != nil {
		return out, err
	}
	index := int64(0)
	for i, p := range prizes {
		if p.ID == picked.ID {
			index = int64(i)
			break
		}
	}
	return lotteryDrawOutcome{
		PrizeID:  picked.ID,
		Name:     lotteryWonName(picked, kind),
		Kind:     kind,
		Value:    value,
		Code:     code,
		CardName: lotteryLogCardName(card, picked, kind),
		Project:  lotteryCardProject(card),
		Index:    index,
	}, nil
}

// lotteryDrawTen 十连抽：一次扣 10 次的钱、连发 10 次奖。
// 全程一个事务：任何一次失败（余额、卡密、写日志）都不扣费、不发奖。
func (s *Server) lotteryDrawTen(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var in struct {
		Mode string `json:"mode"`
		Pay  string `json:"pay"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if in.Mode == "free" {
		fail(w, http.StatusBadRequest, "十连抽只在付费盘开放")
		return
	}
	if !s.lotteryCfgOn("lottery_ten_enabled", false) {
		fail(w, http.StatusForbidden, "十连抽还没开放")
		return
	}
	cost := s.lotteryCfgInt(s.Store.DB, "lottery_ten_cost", 10)
	if cost < 1 {
		cost = 10
	}
	perDraw := cost / 10
	if perDraw < 1 {
		perDraw = 1
	}
	t := lotteryNow()

	items := make([]map[string]any, 0, 10)
	var points, tickets, pointsSpent, ticketsSpent int64
	paidWith := "ticket"
	if in.Pay == "points" {
		paidWith = "points"
	}

	err := s.lotteryTx(func(tx *sql.Tx) error {
		var e error
		pointsSpent, ticketsSpent, e = s.spendTicketsOrPoints(tx, u.ID, int64(cost), in.Pay)
		if e != nil {
			return e
		}
		prizes, err := lotteryDrawablePrizes(tx, "paid")
		if err != nil {
			return err
		}
		if len(prizes) == 0 {
			return lotteryErrorf(http.StatusBadRequest, "这个转盘还没配置奖品")
		}
		for i := 0; i < 10; i++ {
			out, err := s.lotteryDrawOne(tx, u.ID, "paid", prizes, int64(perDraw), t)
			if err != nil {
				return err
			}
			items = append(items, map[string]any{
				"id": out.PrizeID, "name": out.Name, "kind": out.Kind, "value": out.Value,
				"code": out.Code, "card_name": out.CardName, "card_content": out.Code,
				"project": out.Project, "index": out.Index,
			})
		}
		return tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets)
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":            true,
		"items":         items,
		"points":        points,
		"tickets":       tickets,
		"paid_with":     paidWith,
		"points_spent":  pointsSpent,
		"tickets_spent": ticketsSpent,
	})
}

// lotteryCfgOn 读 app_config 里的开关，缺键用 def。
func (s *Server) lotteryCfgOn(key string, def bool) bool {
	var v string
	if err := s.Store.DB.QueryRow(`SELECT v FROM app_config WHERE k=?`, key).Scan(&v); err != nil {
		return def
	}
	switch strings.ToLower(strings.TrimSpace(v)) {
	case "1", "true", "on", "yes":
		return true
	case "0", "false", "off", "no":
		return false
	}
	return def
}

// ---------------------------------------------------------------- 刮刮乐

func (s *Server) lotteryScratch(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var in struct {
		Pay string `json:"pay"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	cost := s.lotteryCfgInt(s.Store.DB, "lottery_scratch_cost", 1)
	t := lotteryNow()

	var prize lotteryPrize
	var card lotteryCard
	var kind, code string
	var value int64
	var freeAvailable bool
	var points, tickets, pointsSpent, ticketsSpent int64
	paidWith := "free"

	err := s.lotteryTx(func(tx *sql.Tx) error {
		prizes, err := lotteryDrawablePrizes(tx, "scratch")
		if err != nil {
			return err
		}
		if len(prizes) == 0 {
			return lotteryErrorf(http.StatusBadRequest, "刮刮乐还没配置奖品")
		}
		today := lotteryToday()
		var lastScratch string
		if err := tx.QueryRow(`SELECT last_scratch_free FROM users WHERE id = ?`, u.ID).
			Scan(&lastScratch); err != nil {
			return err
		}
		freeAvailable = lastScratch != today && s.lotteryCfgInt(tx, "lottery_scratch_free_daily", 1) > 0
		if freeAvailable {
			cost = 0
			if _, err := tx.Exec(`UPDATE users SET last_scratch_free = ? WHERE id = ?`, today, u.ID); err != nil {
				return err
			}
		} else {
			paidWith = "ticket"
			if in.Pay == "points" {
				paidWith = "points"
			}
			var e error
			pointsSpent, ticketsSpent, e = s.spendTicketsOrPoints(tx, u.ID, int64(cost), in.Pay)
			if e != nil {
				return e
			}
		}

		picked, err := lotteryPickWeighted(prizes)
		if err != nil {
			return err
		}
		prize = picked
		kind = picked.Kind
		if kind == "" {
			kind = "none"
		}
		value = picked.Value
		if kind == "card" {
			card, err = lotteryTakeCard(tx, picked, u.ID)
			if err != nil {
				return err
			}
			if card.Code == "" {
				kind, value = "none", 0
			}
			code = card.Code
		}
		switch kind {
		case "points":
			if _, err := tx.Exec(`UPDATE users SET points = points + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
		case "tickets":
			if _, err := tx.Exec(`UPDATE users SET tickets = tickets + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
		}
		if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets); err != nil {
			return err
		}
		if _, err := tx.Exec(
			`INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, card_name, card_content, created_at)`+
				` VALUES (?,?,?,?,?,?,?,?,?)`,
			u.ID, "scratch", lotteryWonName(prize, kind), kind, value, cost, lotteryLogCardName(card, prize, kind), code, t,
		); err != nil {
			return err
		}
		return nil
	})
	if !lotteryReplyErr(w, err) {
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"prize": map[string]any{
			"id": prize.ID, "name": lotteryWonName(prize, kind), "kind": kind, "value": value, "code": code,
			"card_name": lotteryLogCardName(card, prize, kind), "card_content": code,
			"project": lotteryCardProject(card),
		},
		"free":          freeAvailable,
		"cost":          cost,
		"points":        points,
		"tickets":       tickets,
		"paid_with":     paidWith,
		"points_spent":  pointsSpent,
		"tickets_spent": ticketsSpent,
	})
}

// ---------------------------------------------------------------- 潮玩盲盒

type lotteryBoxRound struct {
	ID        int64
	Total     int64
	Hidden    int64
	CreatedAt string
}

func (s *Server) lotteryNewBoxRound(tx *sql.Tx) (lotteryBoxRound, error) {
	size := s.lotteryCfgInt(tx, "lottery_box_size", 12)
	if size < 4 {
		size = 4
	}
	if size > 24 {
		size = 24
	}
	prizes, err := lotteryDrawablePrizes(tx, "box")
	if err != nil {
		return lotteryBoxRound{}, err
	}
	if len(prizes) == 0 {
		return lotteryBoxRound{}, lotteryErrorf(http.StatusBadRequest, "盲盒还没配置奖品")
	}
	t := lotteryNow()
	res, err := tx.Exec(`INSERT INTO box_rounds(total, hidden, created_at) VALUES (?,0,?)`, size, t)
	if err != nil {
		return lotteryBoxRound{}, err
	}
	roundID, err := res.LastInsertId()
	if err != nil {
		return lotteryBoxRound{}, err
	}
	hidden := int64(0)
	for no := 0; no < size; no++ {
		p, err := lotteryPickWeighted(prizes)
		if err != nil {
			return lotteryBoxRound{}, err
		}
		if p.IsHidden == 1 {
			hidden = 1
		}
		if _, err := tx.Exec(
			`INSERT INTO box_slots(round_id, no, prize_id, prize_name, kind, value) VALUES (?,?,?,?,?,?)`,
			roundID, no, p.ID, p.Name, p.Kind, p.Value,
		); err != nil {
			return lotteryBoxRound{}, err
		}
	}
	if _, err := tx.Exec(`UPDATE box_rounds SET hidden = ? WHERE id = ?`, hidden, roundID); err != nil {
		return lotteryBoxRound{}, err
	}
	return s.lotteryBoxRoundByID(tx, roundID)
}

func (s *Server) lotteryBoxRoundByID(q lotteryQ, id int64) (lotteryBoxRound, error) {
	var rd lotteryBoxRound
	err := q.QueryRow(`SELECT id, total, hidden, created_at FROM box_rounds WHERE id = ?`, id).
		Scan(&rd.ID, &rd.Total, &rd.Hidden, &rd.CreatedAt)
	return rd, err
}

// lotteryCurrentBoxRound 等价 Python _current_round：最新一轮拆完就开新的一轮。
func (s *Server) lotteryCurrentBoxRound(tx *sql.Tx) (lotteryBoxRound, error) {
	var latest lotteryBoxRound
	err := tx.QueryRow(
		`SELECT id, total, hidden, created_at FROM box_rounds ORDER BY id DESC LIMIT 1`,
	).Scan(&latest.ID, &latest.Total, &latest.Hidden, &latest.CreatedAt)
	if errors.Is(err, sql.ErrNoRows) {
		return s.lotteryNewBoxRound(tx)
	}
	if err != nil {
		return lotteryBoxRound{}, err
	}
	opened := s.lotteryCount(tx, `SELECT COUNT(*) FROM box_slots WHERE round_id = ? AND opened = 1`, latest.ID)
	if opened >= latest.Total {
		return s.lotteryNewBoxRound(tx)
	}
	return latest, nil
}

func (s *Server) lotteryBoxInfo(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var round lotteryBoxRound
	var opened int64
	var points, tickets, cost int64
	slots := make([]map[string]any, 0, 24)
	var winners []map[string]any

	err := s.lotteryTx(func(tx *sql.Tx) error {
		r, e := s.lotteryCurrentBoxRound(tx)
		if e != nil {
			return e
		}
		round = r

		rows, err := tx.Query(
			`SELECT s.no, s.opened, s.prize_name, s.by_user, u.nick, u.email FROM box_slots s`+
				` LEFT JOIN users u ON u.id = s.by_user WHERE s.round_id = ? ORDER BY s.no`,
			round.ID,
		)
		if err != nil {
			return err
		}
		defer rows.Close()
		opened = 0
		for rows.Next() {
			var no, isOpened, byUser int64
			var prizeName string
			var nick, email sql.NullString
			if err := rows.Scan(&no, &isOpened, &prizeName, &byUser, &nick, &email); err != nil {
				return err
			}
			if isOpened != 0 {
				opened++
				n := nick.String
				if n == "" {
					n = strings.SplitN(email.String, "@", 2)[0]
				}
				by := ""
				if r := []rune(n); len(r) >= 2 {
					by = string(r[:2]) + "***"
				} else if len(r) == 1 {
					by = string(r) + "***"
				}
				slots = append(slots, map[string]any{
					"no":     no,
					"opened": 1,
					"prize":  prizeName,
					"by_me":  byUser == u.ID,
					"by":     by,
				})
			} else {
				slots = append(slots, map[string]any{"no": no, "opened": 0})
			}
		}
		if err := rows.Err(); err != nil {
			return err
		}
		if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets); err != nil {
			return err
		}
		cost = int64(s.lotteryCfgInt(tx, "lottery_box_cost", 1))
		winners, e = s.lotteryLastWinners(tx)
		return e
	})
	if !lotteryReplyErr(w, err) {
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"round": map[string]any{
			"id": round.ID, "total": round.Total, "opened": opened, "hidden": round.Hidden != 0,
		},
		"slots":             slots,
		"cost":              cost,
		"points":            points,
		"tickets":           tickets,
		"points_per_ticket": s.lotteryPointsPerTicket(s.Store.DB),
		"winners":           winners,
	})
}

func (s *Server) lotteryBoxOpen(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var in struct {
		No  int64  `json:"no"`
		Pay string `json:"pay"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if in.No < 0 || in.No > 64 {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	cost := s.lotteryCfgInt(s.Store.DB, "lottery_box_cost", 1)
	t := lotteryNow()

	var round lotteryBoxRound
	var card lotteryCard
	var prizeName, kind, code string
	var value int64
	var left, points, tickets, pointsSpent, ticketsSpent int64
	paidWith := "ticket"
	if in.Pay == "points" {
		paidWith = "points"
	}

	err := s.lotteryTx(func(tx *sql.Tx) error {
		var err error
		round, err = s.lotteryCurrentBoxRound(tx)
		if err != nil {
			return err
		}
		var slotID, slotPrizeID, slotValue, slotOpened int64
		var slotKind string
		err = tx.QueryRow(
			`SELECT id, prize_id, prize_name, kind, value, opened FROM box_slots WHERE round_id = ? AND no = ?`,
			round.ID, in.No,
		).Scan(&slotID, &slotPrizeID, &prizeName, &slotKind, &slotValue, &slotOpened)
		if errors.Is(err, sql.ErrNoRows) {
			return lotteryErrorf(http.StatusNotFound, "这个盒子不存在")
		}
		if err != nil {
			return err
		}
		if slotOpened != 0 {
			return lotteryErrorf(http.StatusConflict, "这个盒子已经被拆了，换一个")
		}
		var e error
		pointsSpent, ticketsSpent, e = s.spendTicketsOrPoints(tx, u.ID, int64(cost), in.Pay)
		if e != nil {
			return e
		}
		if _, err := tx.Exec(
			`UPDATE box_slots SET opened = 1, by_user = ?, opened_at = ? WHERE id = ?`, u.ID, t, slotID,
		); err != nil {
			return err
		}
		kind = slotKind
		if kind == "" {
			kind = "none"
		}
		value = slotValue
		if kind == "card" {
			var boxPrize lotteryPrize
			boxPrize.ID = slotPrizeID
			_ = tx.QueryRow(`SELECT pool_name, pool_project FROM lottery_prizes WHERE id = ?`, slotPrizeID).
				Scan(&boxPrize.PoolName, &boxPrize.PoolProject)
			card, err = lotteryTakeCard(tx, boxPrize, u.ID)
			if err != nil {
				return err
			}
			if card.Code == "" {
				kind, value = "none", 0
			}
			code = card.Code
		}
		switch kind {
		case "points":
			if _, err := tx.Exec(`UPDATE users SET points = points + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
		case "tickets":
			if _, err := tx.Exec(`UPDATE users SET tickets = tickets + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
		}
		if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets); err != nil {
			return err
		}
		if _, err := tx.Exec(
			`INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, card_name, card_content, created_at)`+
				` VALUES (?,?,?,?,?,?,?,?,?)`,
			u.ID, "box", prizeName, kind, value, cost,
			lotteryLogCardName(card, lotteryPrize{Name: prizeName}, kind), code, t,
		); err != nil {
			return err
		}
		left = s.lotteryCount(tx, `SELECT COUNT(*) FROM box_slots WHERE round_id = ? AND opened = 0`, round.ID)
		return nil
	})
	if !lotteryReplyErr(w, err) {
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true,
		"no": in.No,
		"prize": map[string]any{
			"name": prizeName, "kind": kind, "value": value, "code": code,
			"card_name": lotteryLogCardName(card, lotteryPrize{Name: prizeName}, kind), "card_content": code,
			"project": lotteryCardProject(card),
		},
		"hidden":        round.Hidden != 0,
		"left":          left,
		"points":        points,
		"tickets":       tickets,
		"paid_with":     paidWith,
		"points_spent":  pointsSpent,
		"tickets_spent": ticketsSpent,
	})
}

// ---------------------------------------------------------------- 后台：奖品

func (s *Server) adminLotteryPrizes(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(
		`SELECT ` + lotteryPrizeCols + ` FROM lottery_prizes ORDER BY mode DESC, sort_order ASC, id ASC`,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取奖品失败")
		return
	}
	prizes := make([]lotteryPrize, 0, 32)
	for rows.Next() {
		p, err := lotteryScanPrize(rows.Scan)
		if err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取奖品失败")
			return
		}
		prizes = append(prizes, p)
	}
	err = rows.Err()
	rows.Close() // 连接池只有 1 个连接，必须先放掉再查卡密数
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取奖品失败")
		return
	}

	items := make([]map[string]any, 0, len(prizes))
	for _, p := range prizes {
		item := map[string]any{
			"id":           p.ID,
			"mode":         p.Mode,
			"name":         p.Name,
			"kind":         p.Kind,
			"value":        p.Value,
			"weight":       p.Weight,
			"enabled":      p.Enabled,
			"sort_order":   p.SortOrder,
			"is_hidden":    p.IsHidden,
			"created_at":   p.CreatedAt,
			"updated_at":   p.UpdatedAt,
			"pool_name":    p.PoolName,
			"pool_project": p.PoolProject,
		}
		if p.Kind == "card" {
			// 绑了池就按池统计，否则按老的 prize_id 统计。
			if strings.TrimSpace(p.PoolName) != "" {
				item["card_unused"] = s.lotteryCount(s.Store.DB,
					`SELECT COUNT(*) FROM lottery_cards WHERE name = ? AND project = ? AND used_by = 0`,
					p.PoolName, p.PoolProject)
				item["card_used"] = s.lotteryCount(s.Store.DB,
					`SELECT COUNT(*) FROM lottery_cards WHERE name = ? AND project = ? AND used_by != 0`,
					p.PoolName, p.PoolProject)
			} else {
				item["card_unused"] = s.lotteryCount(s.Store.DB,
					`SELECT COUNT(*) FROM lottery_cards WHERE prize_id = ? AND used_by = 0`, p.ID)
				item["card_used"] = s.lotteryCount(s.Store.DB,
					`SELECT COUNT(*) FROM lottery_cards WHERE prize_id = ? AND used_by != 0`, p.ID)
			}
		}
		items = append(items, item)
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

// adminLotteryPools 列出所有卡密池：(name, project) 聚合的未用 / 已用数量。
// 没名字的老卡密不算池，只能走 prize_id 绑定。
func (s *Server) adminLotteryPools(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(
		`SELECT name, project, SUM(used_by = 0) AS unused, SUM(used_by != 0) AS used` +
			` FROM lottery_cards WHERE name != '' GROUP BY name, project ORDER BY name, project`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取卡密池失败")
		return
	}
	defer rows.Close()
	items := make([]map[string]any, 0, 16)
	for rows.Next() {
		var name, project string
		var unused, used int64
		if err := rows.Scan(&name, &project, &unused, &used); err != nil {
			fail(w, http.StatusInternalServerError, "读取卡密池失败")
			return
		}
		items = append(items, map[string]any{
			"name": name, "project": project,
			"unused": unused, "used": used, "total": unused + used,
		})
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取卡密池失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

type lotteryPrizeIn struct {
	Mode        string          `json:"mode"`
	Name        string          `json:"name"`
	Kind        string          `json:"kind"`
	Value       int64           `json:"value"`
	Weight      int64           `json:"weight"`
	Enabled     lotteryFlexBool `json:"enabled"`
	SortOrder   int64           `json:"sort_order"`
	IsHidden    int64           `json:"is_hidden"`
	PoolName    string          `json:"pool_name"`
	PoolProject string          `json:"pool_project"`
}

// lotteryDecodePrizeIn 与 pydantic 的 PrizeIn 默认值/范围对齐。
func lotteryDecodePrizeIn(r *http.Request) (lotteryPrizeIn, error) {
	in := lotteryPrizeIn{Mode: "free", Kind: "none", Weight: 10, Enabled: true}
	if err := lotteryDecode(r, &in); err != nil {
		return in, lotteryErrorf(http.StatusBadRequest, "参数不合法")
	}
	if len([]rune(in.Name)) < 1 || len([]rune(in.Name)) > 40 {
		return in, lotteryErrorf(http.StatusBadRequest, "name 长度必须是 1-40")
	}
	if len([]rune(in.Mode)) > 8 || len([]rune(in.Kind)) > 16 {
		return in, lotteryErrorf(http.StatusBadRequest, "参数不合法")
	}
	if len([]rune(strings.TrimSpace(in.PoolName))) > 40 || len([]rune(strings.TrimSpace(in.PoolProject))) > 40 {
		return in, lotteryErrorf(http.StatusBadRequest, "卡密池名称/项目最长 40 字")
	}
	if in.Value < 0 || in.Value > 1_000_000 || in.Weight < 1 || in.Weight > 1_000_000 ||
		in.SortOrder < 0 || in.SortOrder > 99_999 || in.IsHidden < 0 || in.IsHidden > 1 {
		return in, lotteryErrorf(http.StatusBadRequest, "参数不合法")
	}
	return in, nil
}

func (s *Server) adminLotteryAddPrize(w http.ResponseWriter, r *http.Request) {
	in, err := lotteryDecodePrizeIn(r)
	if !lotteryReplyErr(w, err) {
		return
	}
	if in.Mode != "free" && in.Mode != "paid" && in.Mode != "scratch" && in.Mode != "box" {
		fail(w, http.StatusBadRequest, "mode 只能是 free / paid / scratch / box")
		return
	}
	t := lotteryNow()
	enabled := int64(0)
	if bool(in.Enabled) {
		enabled = 1
	}
	res, err := s.Store.DB.Exec(
		`INSERT INTO lottery_prizes(mode, name, kind, value, weight, enabled, sort_order, is_hidden,`+
			` pool_name, pool_project, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)`,
		in.Mode, strings.TrimSpace(in.Name), in.Kind, in.Value, in.Weight, enabled, in.SortOrder, in.IsHidden,
		strings.TrimSpace(in.PoolName), strings.TrimSpace(in.PoolProject), t, t,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存失败")
		return
	}
	id, _ := res.LastInsertId()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "id": id})
}

func (s *Server) adminLotteryUpdatePrize(w http.ResponseWriter, r *http.Request) {
	prizeID, err := strconv.ParseInt(r.PathValue("prize_id"), 10, 64)
	if err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	in, err := lotteryDecodePrizeIn(r)
	if !lotteryReplyErr(w, err) {
		return
	}
	enabled := int64(0)
	if bool(in.Enabled) {
		enabled = 1
	}
	// 注意：Python 的更新接口不校验 mode 取值范围。
	res, err := s.Store.DB.Exec(
		`UPDATE lottery_prizes SET mode=?, name=?, kind=?, value=?, weight=?, enabled=?, sort_order=?,`+
			` is_hidden=?, pool_name=?, pool_project=?, updated_at=? WHERE id=?`,
		in.Mode, strings.TrimSpace(in.Name), in.Kind, in.Value, in.Weight, enabled,
		in.SortOrder, in.IsHidden, strings.TrimSpace(in.PoolName), strings.TrimSpace(in.PoolProject),
		lotteryNow(), prizeID,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "奖品不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminLotteryDelPrize(w http.ResponseWriter, r *http.Request) {
	prizeID, err := strconv.ParseInt(r.PathValue("prize_id"), 10, 64)
	if err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM lottery_prizes WHERE id = ?`, prizeID); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// ---------------------------------------------------------------- 后台：发放 / 记录

func (s *Server) adminLotteryGrant(w http.ResponseWriter, r *http.Request) {
	var in struct {
		UserID  int64 `json:"user_id"`
		Points  int64 `json:"points"`
		Tickets int64 `json:"tickets"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if in.Points < -1_000_000 || in.Points > 1_000_000 ||
		in.Tickets < -1_000_000 || in.Tickets > 1_000_000 {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	var points, tickets int64
	err := s.lotteryTx(func(tx *sql.Tx) error {
		var curPoints, curTickets int64
		if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, in.UserID).
			Scan(&curPoints, &curTickets); err != nil {
			if errors.Is(err, sql.ErrNoRows) {
				return lotteryErrorf(http.StatusNotFound, "用户不存在")
			}
			return err
		}
		points = curPoints + in.Points
		if points < 0 {
			points = 0
		}
		tickets = curTickets + in.Tickets
		if tickets < 0 {
			tickets = 0
		}
		_, err := tx.Exec(`UPDATE users SET points=?, tickets=? WHERE id=?`, points, tickets, in.UserID)
		return err
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "points": points, "tickets": tickets})
}

func (s *Server) adminLotteryLogs(w http.ResponseWriter, r *http.Request) {
	limit := lotteryIntQuery(r, "limit", 100, 1, 500)
	offset := lotteryIntQuery(r, "offset", 0, 0, 1<<62)
	total := s.lotteryCount(s.Store.DB, `SELECT COUNT(*) FROM lottery_logs`)
	rows, err := s.Store.DB.Query(
		`SELECT l.id, l.user_id, l.mode, l.prize_name, l.kind, l.value, l.cost, l.card_name, l.created_at, u.email, u.nick`+
			` FROM lottery_logs l JOIN users u ON u.id = l.user_id ORDER BY l.id DESC LIMIT ? OFFSET ?`,
		limit, offset,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取记录失败")
		return
	}
	defer rows.Close()
	items := make([]map[string]any, 0)
	for rows.Next() {
		var id, userID, value, cost int64
		var mode, prizeName, kind, cardName, createdAt, email, nick string
		if err := rows.Scan(&id, &userID, &mode, &prizeName, &kind, &value, &cost, &cardName, &createdAt, &email, &nick); err != nil {
			fail(w, http.StatusInternalServerError, "读取记录失败")
			return
		}
		items = append(items, map[string]any{
			"id": id, "user_id": userID, "mode": mode, "prize_name": prizeName,
			"card_name": cardName,
			"kind":      kind, "value": value, "cost": cost, "created_at": createdAt,
			"email": email, "nick": nick,
		})
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取记录失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "total": total, "items": items})
}

// ---------------------------------------------------------------- 后台：卡密池

// lotteryMaskCode 前面留 4 位，其余打码；短卡密整条打码。
func lotteryMaskCode(code string) string {
	r := []rune(code)
	if len(r) <= 4 {
		return "****"
	}
	return string(r[:4]) + "****"
}

// lotteryCardFilter 把 ?project=&status=&q= 翻成 SQL 片段（表别名固定为 c）。
func lotteryCardFilter(r *http.Request) (string, []any) {
	q := r.URL.Query()
	cond := []string{"1=1"}
	args := make([]any, 0, 5)
	if p := strings.TrimSpace(q.Get("project")); p != "" {
		cond = append(cond, "c.project = ?")
		args = append(args, p)
	}
	switch q.Get("status") {
	case "unused":
		cond = append(cond, "c.used_by = 0")
	case "used":
		cond = append(cond, "c.used_by != 0")
	}
	if kw := strings.TrimSpace(q.Get("q")); kw != "" {
		like := "%" + kw + "%"
		cond = append(cond, "(c.name LIKE ? OR c.project LIKE ? OR c.code LIKE ?)")
		args = append(args, like, like, like)
	}
	return strings.Join(cond, " AND "), args
}

// lotteryUniqueIDs 去重并丢掉非法 id；批量接口统一走它。
func lotteryUniqueIDs(in []int64) []int64 {
	out := make([]int64, 0, len(in))
	seen := make(map[int64]bool, len(in))
	for _, id := range in {
		if id > 0 && !seen[id] {
			seen[id] = true
			out = append(out, id)
		}
	}
	return out
}

// lotteryInPlaceholders 生成 "?,?,?" 与参数。
func lotteryInPlaceholders(ids []int64) (string, []any) {
	ph := make([]string, len(ids))
	args := make([]any, len(ids))
	for i, id := range ids {
		ph[i] = "?"
		args[i] = id
	}
	return strings.Join(ph, ","), args
}

// adminLotteryCards 带 prize_id 时回老版的用量统计，否则分页列卡密。
func (s *Server) adminLotteryCards(w http.ResponseWriter, r *http.Request) {
	prizeID, hasPrize := lotteryIntParam(r, "prize_id")
	if hasPrize {
		unused := s.lotteryCount(s.Store.DB,
			`SELECT COUNT(*) FROM lottery_cards WHERE prize_id=? AND used_by=0`, prizeID)
		used := s.lotteryCount(s.Store.DB,
			`SELECT COUNT(*) FROM lottery_cards WHERE prize_id=? AND used_by!=0`, prizeID)
		writeJSON(w, http.StatusOK, map[string]any{
			"ok": true, "prize_id": prizeID, "unused": unused, "used": used,
		})
		return
	}

	where, args := lotteryCardFilter(r)
	limit := lotteryIntQuery(r, "limit", 50, 1, 500)
	offset := lotteryIntQuery(r, "offset", 0, 0, 1<<62)
	total := s.lotteryCount(s.Store.DB, `SELECT COUNT(*) FROM lottery_cards c WHERE `+where, args...)

	rows, err := s.Store.DB.Query(
		`SELECT c.id, c.prize_id, c.name, c.project, c.note, c.code, c.used_by, c.used_at, c.created_at,`+
			` u.nick, u.email FROM lottery_cards c LEFT JOIN users u ON u.id = c.used_by`+
			` WHERE `+where+` ORDER BY c.id DESC LIMIT ? OFFSET ?`,
		append(args, limit, offset)...,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取卡密失败")
		return
	}
	defer rows.Close()
	items := make([]map[string]any, 0)
	for rows.Next() {
		var id, prizeID, usedBy int64
		var name, project, note, code, usedAt, createdAt string
		var nick, email sql.NullString
		if err := rows.Scan(&id, &prizeID, &name, &project, &note, &code, &usedBy,
			&usedAt, &createdAt, &nick, &email); err != nil {
			fail(w, http.StatusInternalServerError, "读取卡密失败")
			return
		}
		usedNick := ""
		if usedBy != 0 {
			usedNick = nick.String
			if usedNick == "" {
				usedNick = strings.SplitN(email.String, "@", 2)[0]
			}
		}
		items = append(items, map[string]any{
			"id": id, "prize_id": prizeID, "name": name, "project": project, "note": note,
			"code_masked": lotteryMaskCode(code), "used_by": usedBy, "used_at": usedAt,
			"used_nick": usedNick, "created_at": createdAt,
		})
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取卡密失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "total": total, "items": items})
}

func (s *Server) adminLotteryCardProjects(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(
		`SELECT DISTINCT project FROM lottery_cards WHERE project != '' ORDER BY project`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取项目失败")
		return
	}
	defer rows.Close()
	items := make([]string, 0, 8)
	for rows.Next() {
		var p string
		if err := rows.Scan(&p); err != nil {
			fail(w, http.StatusInternalServerError, "读取项目失败")
			return
		}
		items = append(items, p)
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取项目失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

// adminLotteryImportCards 两种入参：
// 新：{name, project, note, lines[]}（prize_id 可选，0 表示进通用池）；
// 老：{prize_id, text}（控制台奖品页用）。
func (s *Server) adminLotteryImportCards(w http.ResponseWriter, r *http.Request) {
	var in struct {
		PrizeID int64    `json:"prize_id"`
		Text    string   `json:"text"`
		Name    string   `json:"name"`
		Project string   `json:"project"`
		Note    string   `json:"note"`
		Lines   []string `json:"lines"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	name := strings.TrimSpace(in.Name)
	project := strings.TrimSpace(in.Project)
	raw := in.Lines
	if len(raw) == 0 && in.Text != "" {
		if len([]rune(in.Text)) > 200_000 {
			fail(w, http.StatusBadRequest, "一次导入的内容太多了")
			return
		}
		raw = strings.Split(in.Text, "\n")
	}

	seen := map[string]bool{}
	codes := make([]string, 0, 16)
	for _, line := range raw {
		code := lotteryStripSpace(strings.TrimSuffix(line, "\r"))
		if code == "" || seen[code] {
			continue
		}
		seen[code] = true
		codes = append(codes, code)
	}
	if len(codes) == 0 {
		fail(w, http.StatusBadRequest, "没有识别到卡密")
		return
	}
	if len([]rune(name)) > 40 || len([]rune(project)) > 40 || len([]rune(in.Note)) > 200 || len(codes) > 5000 {
		fail(w, http.StatusBadRequest, "名称/项目/备注太长，或一次导入超过 5000 条")
		return
	}

	added := int64(0)
	var unused int64
	err := s.lotteryTx(func(tx *sql.Tx) error {
		if in.PrizeID != 0 {
			var n int64
			if err := tx.QueryRow(
				`SELECT COUNT(*) FROM lottery_prizes WHERE id=? AND kind='card'`, in.PrizeID,
			).Scan(&n); err != nil {
				return err
			}
			if n == 0 {
				return lotteryErrorf(http.StatusBadRequest, "这个奖品不是卡密类型")
			}
		}
		t := lotteryNow()
		for _, code := range codes {
			// code 全库唯一：同名同项目重复、跨项目重复都会被 OR IGNORE 跳过。
			res, err := tx.Exec(
				`INSERT OR IGNORE INTO lottery_cards(prize_id, code, name, project, note, created_at)`+
					` VALUES (?,?,?,?,?,?)`,
				in.PrizeID, code, name, project, strings.TrimSpace(in.Note), t,
			)
			if err != nil {
				return err
			}
			c, _ := res.RowsAffected()
			added += c
		}
		if in.PrizeID != 0 {
			unused = s.lotteryCount(tx,
				`SELECT COUNT(*) FROM lottery_cards WHERE prize_id=? AND used_by=0`, in.PrizeID)
		} else {
			unused = s.lotteryCount(tx, `SELECT COUNT(*) FROM lottery_cards WHERE used_by=0`)
		}
		return nil
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "added": added, "duplicated": int64(len(codes)) - added, "unused": unused,
	})
}

func (s *Server) adminLotteryUpdateCard(w http.ResponseWriter, r *http.Request) {
	id, err := strconv.ParseInt(r.PathValue("card_id"), 10, 64)
	if err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	var in struct {
		Name    *string `json:"name"`
		Project *string `json:"project"`
		Note    *string `json:"note"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	sets := make([]string, 0, 3)
	args := make([]any, 0, 4)
	if in.Name != nil {
		if n := strings.TrimSpace(*in.Name); len([]rune(n)) <= 40 {
			sets = append(sets, "name = ?")
			args = append(args, n)
		} else {
			fail(w, http.StatusBadRequest, "名称最长 40 字")
			return
		}
	}
	if in.Project != nil {
		if p := strings.TrimSpace(*in.Project); len([]rune(p)) <= 40 {
			sets = append(sets, "project = ?")
			args = append(args, p)
		} else {
			fail(w, http.StatusBadRequest, "项目最长 40 字")
			return
		}
	}
	if in.Note != nil {
		if n := strings.TrimSpace(*in.Note); len([]rune(n)) <= 200 {
			sets = append(sets, "note = ?")
			args = append(args, n)
		} else {
			fail(w, http.StatusBadRequest, "备注最长 200 字")
			return
		}
	}
	if len(sets) == 0 {
		fail(w, http.StatusBadRequest, "没有要修改的字段")
		return
	}
	args = append(args, id)
	res, err := s.Store.DB.Exec(`UPDATE lottery_cards SET `+strings.Join(sets, ", ")+` WHERE id = ?`, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "卡密不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminLotteryDelCard(w http.ResponseWriter, r *http.Request) {
	id, err := strconv.ParseInt(r.PathValue("card_id"), 10, 64)
	if err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	var usedBy int64
	err = s.Store.DB.QueryRow(`SELECT used_by FROM lottery_cards WHERE id = ?`, id).Scan(&usedBy)
	if errors.Is(err, sql.ErrNoRows) {
		fail(w, http.StatusNotFound, "卡密不存在")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	if usedBy != 0 {
		fail(w, http.StatusConflict, "已经发出去的卡密不能删除")
		return
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM lottery_cards WHERE id = ?`, id); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminLotteryClearCards(w http.ResponseWriter, r *http.Request) {
	prizeID, ok := lotteryIntParam(r, "prize_id")
	if !ok {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if _, err := s.Store.DB.Exec(
		`DELETE FROM lottery_cards WHERE prize_id=? AND used_by=0`, prizeID,
	); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// adminLotteryBatchDelCards 只删未使用的；已使用的跳过并在 skipped 里报数。
func (s *Server) adminLotteryBatchDelCards(w http.ResponseWriter, r *http.Request) {
	var in struct {
		IDs []int64 `json:"ids"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	ids := lotteryUniqueIDs(in.IDs)
	if len(ids) == 0 {
		fail(w, http.StatusBadRequest, "没有选中卡密")
		return
	}
	if len(ids) > 5000 {
		fail(w, http.StatusBadRequest, "一次最多删除 5000 条")
		return
	}
	var deleted, skipped int64
	err := s.lotteryTx(func(tx *sql.Tx) error {
		ph, args := lotteryInPlaceholders(ids)
		skipped = s.lotteryCount(tx,
			`SELECT COUNT(*) FROM lottery_cards WHERE used_by != 0 AND id IN (`+ph+`)`, args...)
		res, err := tx.Exec(
			`DELETE FROM lottery_cards WHERE used_by = 0 AND id IN (`+ph+`)`, args...)
		if err != nil {
			return err
		}
		deleted, _ = res.RowsAffected()
		return nil
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "deleted": deleted, "skipped": skipped})
}

// adminLotteryClearUsedCards 用户主动清历史：按项目（或全部）删已使用的卡密。
func (s *Server) adminLotteryClearUsedCards(w http.ResponseWriter, r *http.Request) {
	var in struct {
		Project string `json:"project"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	query := `DELETE FROM lottery_cards WHERE used_by != 0`
	args := make([]any, 0, 1)
	if p := strings.TrimSpace(in.Project); p != "" {
		query += ` AND project = ?`
		args = append(args, p)
	}
	res, err := s.Store.DB.Exec(query, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	deleted, _ := res.RowsAffected()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "deleted": deleted})
}

func (s *Server) adminLotteryBatchMoveCards(w http.ResponseWriter, r *http.Request) {
	var in struct {
		IDs     []int64 `json:"ids"`
		Project string  `json:"project"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	ids := lotteryUniqueIDs(in.IDs)
	if len(ids) == 0 {
		fail(w, http.StatusBadRequest, "没有选中卡密")
		return
	}
	if len(ids) > 5000 {
		fail(w, http.StatusBadRequest, "一次最多移动 5000 条")
		return
	}
	project := strings.TrimSpace(in.Project)
	if len([]rune(project)) > 40 {
		fail(w, http.StatusBadRequest, "项目最长 40 字")
		return
	}
	ph, args := lotteryInPlaceholders(ids)
	args = append([]any{project}, args...)
	res, err := s.Store.DB.Exec(
		`UPDATE lottery_cards SET project = ? WHERE id IN (`+ph+`)`, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "修改失败")
		return
	}
	moved, _ := res.RowsAffected()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "moved": moved})
}

// adminLotteryExportCards 按当前筛选导出纯文本，一行一条 code（打码前的原文）。
func (s *Server) adminLotteryExportCards(w http.ResponseWriter, r *http.Request) {
	where, args := lotteryCardFilter(r)
	rows, err := s.Store.DB.Query(
		`SELECT c.code FROM lottery_cards c WHERE `+where+` ORDER BY c.id`, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "导出失败")
		return
	}
	defer rows.Close()
	var b strings.Builder
	for rows.Next() {
		var code string
		if err := rows.Scan(&code); err != nil {
			fail(w, http.StatusInternalServerError, "导出失败")
			return
		}
		b.WriteString(code)
		b.WriteByte('\n')
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "导出失败")
		return
	}
	w.Header().Set("Content-Type", "text/plain; charset=utf-8")
	w.Header().Set("Content-Disposition",
		`attachment; filename="cards-`+lotteryToday()+`.txt"`)
	w.WriteHeader(http.StatusOK)
	_, _ = io.WriteString(w, b.String())
}

// ---------------------------------------------------------------- 兑换码

const lotteryRedeemAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

// lotteryNewRedeemCode 生成 XY-XXXX-XXXX-XXXX。
func lotteryNewRedeemCode() string {
	b := make([]byte, 12)
	max := big.NewInt(int64(len(lotteryRedeemAlphabet)))
	for i := range b {
		n, err := rand.Int(rand.Reader, max)
		if err != nil {
			b[i] = lotteryRedeemAlphabet[i%len(lotteryRedeemAlphabet)]
			continue
		}
		b[i] = lotteryRedeemAlphabet[n.Int64()]
	}
	s := string(b)
	return "XY-" + s[0:4] + "-" + s[4:8] + "-" + s[8:12]
}

func (s *Server) adminLotteryGenRedeems(w http.ResponseWriter, r *http.Request) {
	in := struct {
		Kind  string `json:"kind"`
		Value int64  `json:"value"`
		Count int64  `json:"count"`
		Batch string `json:"batch"`
	}{Kind: "points", Count: 1}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	if in.Kind != "points" && in.Kind != "tickets" {
		fail(w, http.StatusBadRequest, "kind 只能是 points / tickets")
		return
	}
	if in.Value < 1 || in.Value > 1_000_000 || in.Count < 1 || in.Count > 200 || len([]rune(in.Batch)) > 40 {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	batch := strings.TrimSpace(in.Batch)
	t := lotteryNow()
	items := make([]map[string]any, 0, in.Count)

	err := s.lotteryTx(func(tx *sql.Tx) error {
		for i := int64(0); i < in.Count; i++ {
			for try := 0; try < 12; try++ {
				code := lotteryNewRedeemCode()
				res, err := tx.Exec(
					`INSERT OR IGNORE INTO lottery_redeem_codes(code, kind, value, batch, created_at)`+
						` VALUES (?,?,?,?,?)`,
					code, in.Kind, in.Value, batch, t,
				)
				if err != nil {
					return err
				}
				if n, _ := res.RowsAffected(); n == 1 {
					items = append(items, map[string]any{
						"code": code, "kind": in.Kind, "value": in.Value,
					})
					break
				}
			}
		}
		return nil
	})
	if !lotteryReplyErr(w, err) {
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "batch": batch, "items": items})
}

func (s *Server) adminLotteryListRedeems(w http.ResponseWriter, r *http.Request) {
	used := r.URL.Query().Get("used")
	if used == "" {
		used = "all"
	}
	limit := lotteryIntQuery(r, "limit", 200, 1, 1000)
	where := ""
	switch used {
	case "0":
		where = " WHERE r.used_by = 0"
	case "1":
		where = " WHERE r.used_by != 0"
	}
	rows, err := s.Store.DB.Query(
		`SELECT r.id, r.code, r.kind, r.value, r.batch, r.used_by, r.used_at, r.created_at, u.nick, u.email`+
			` FROM lottery_redeem_codes r LEFT JOIN users u ON u.id = r.used_by`+where+
			` ORDER BY r.id DESC LIMIT ?`,
		limit,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取兑换码失败")
		return
	}
	defer rows.Close()
	items := make([]map[string]any, 0)
	for rows.Next() {
		var id, value, usedBy int64
		var code, kind, batch, usedAt, createdAt string
		var nick, email sql.NullString
		if err := rows.Scan(&id, &code, &kind, &value, &batch, &usedBy, &usedAt, &createdAt, &nick, &email); err != nil {
			fail(w, http.StatusInternalServerError, "读取兑换码失败")
			return
		}
		usedNick := ""
		if usedBy != 0 {
			n := nick.String
			if n == "" {
				n = strings.SplitN(email.String, "@", 2)[0]
			}
			usedNick = n
		}
		items = append(items, map[string]any{
			"id": id, "code": code, "kind": kind, "value": value, "batch": batch,
			"used_by": usedBy, "used_at": usedAt, "created_at": createdAt, "used_nick": usedNick,
		})
	}
	if err := rows.Err(); err != nil {
		fail(w, http.StatusInternalServerError, "读取兑换码失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items})
}

func (s *Server) lotteryRedeem(w http.ResponseWriter, r *http.Request, u lotteryUser) {
	var in struct {
		Code string `json:"code"`
	}
	if err := lotteryDecode(r, &in); err != nil {
		fail(w, http.StatusBadRequest, "参数不合法")
		return
	}
	code := strings.ToUpper(lotteryStripSpace(in.Code))
	if code == "" {
		fail(w, http.StatusBadRequest, "请输入兑换码")
		return
	}
	t := lotteryNow()

	var kind, label string
	var value, points, tickets int64

	err := s.lotteryTx(func(tx *sql.Tx) error {
		var rowID, rowValue, rowUsedBy int64
		var rowCode, rowKind, rowBatch, rowUsedAt, rowCreatedAt string
		err := tx.QueryRow(
			`SELECT id, code, kind, value, batch, used_by, used_at, created_at`+
				` FROM lottery_redeem_codes WHERE code = ? AND used_by = 0`, code,
		).Scan(&rowID, &rowCode, &rowKind, &rowValue, &rowBatch, &rowUsedBy, &rowUsedAt, &rowCreatedAt)
		if errors.Is(err, sql.ErrNoRows) {
			return lotteryErrorf(http.StatusNotFound, "兑换码无效或已经被使用")
		}
		if err != nil {
			return err
		}
		res, err := tx.Exec(
			`UPDATE lottery_redeem_codes SET used_by = ?, used_at = ? WHERE id = ? AND used_by = 0`,
			u.ID, t, rowID,
		)
		if err != nil {
			return err
		}
		if n, _ := res.RowsAffected(); n == 0 {
			return lotteryErrorf(http.StatusConflict, "这个兑换码刚刚被用掉了")
		}
		kind = rowKind
		value = rowValue
		switch kind {
		case "points":
			if _, err := tx.Exec(`UPDATE users SET points = points + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
			label = fmt.Sprintf("兑换码 +%d 积分", value)
		case "tickets":
			if _, err := tx.Exec(`UPDATE users SET tickets = tickets + ? WHERE id = ?`, value, u.ID); err != nil {
				return err
			}
			label = fmt.Sprintf("兑换码 +%d 张抽奖券", value)
		default:
			return lotteryErrorf(http.StatusBadRequest, "兑换码类型不正确")
		}
		if err := tx.QueryRow(`SELECT points, tickets FROM users WHERE id = ?`, u.ID).
			Scan(&points, &tickets); err != nil {
			return err
		}
		_, err = tx.Exec(
			`INSERT INTO lottery_logs(user_id, mode, prize_name, kind, value, cost, created_at)`+
				` VALUES (?,?,?,?,?,0,?)`,
			u.ID, "redeem", label, kind, value, t,
		)
		return err
	})
	if !lotteryReplyErr(w, err) {
		return
	}

	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "kind": kind, "value": value, "points": points, "tickets": tickets,
	})
}

// ---------------------------------------------------------------- 参数小工具

// lotteryIntQuery 取整数查询参数；缺省/非法用 def，并夹到 [min,max]。
func lotteryIntQuery(r *http.Request, name string, def, min, max int64) int64 {
	v := r.URL.Query().Get(name)
	if v == "" {
		return def
	}
	n, err := strconv.ParseInt(v, 10, 64)
	if err != nil {
		return def
	}
	if n < min {
		n = min
	}
	if n > max {
		n = max
	}
	return n
}

func lotteryIntParam(r *http.Request, name string) (int64, bool) {
	v := r.URL.Query().Get(name)
	if v == "" {
		return 0, false
	}
	n, err := strconv.ParseInt(v, 10, 64)
	return n, err == nil
}
