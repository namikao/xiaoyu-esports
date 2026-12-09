package api

import (
	"net/http"
	"strings"
	"time"
)

// 后台用户管理：列表 / 编辑 / 删除 / 重置密码。全部走 requireAdmin。
func (s *Server) registerAdminUsers(m *http.ServeMux) {
	m.HandleFunc("GET /api/admin/users", s.requireAdmin(s.adminUsers))
	m.HandleFunc("PATCH /api/admin/users/{id}", s.requireAdmin(s.adminPatchUser))
	m.HandleFunc("DELETE /api/admin/users/{id}", s.requireAdmin(s.adminDeleteUser))
	m.HandleFunc("POST /api/admin/users/{id}/reset_password", s.requireAdmin(s.adminResetPassword))
}

type adminUserItem struct {
	ID        int64  `json:"id"`
	Email     string `json:"email"`
	Nick      string `json:"nick"`
	Avatar    string `json:"avatar"`
	Points    int64  `json:"points"`
	Tickets   int64  `json:"tickets"`
	CreatedAt string `json:"created_at"`
	LastSeen  string `json:"last_seen"`
	IsAgent   bool   `json:"is_agent"`
	Banned    bool   `json:"banned"`
	Online    bool   `json:"online"`
	SortOrder int64  `json:"sort_order"`
}

func (s *Server) adminUsers(w http.ResponseWriter, r *http.Request) {
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	limit := svcClamp(svcQueryInt(r, "limit", 20), 1, 200)
	offset := svcQueryInt(r, "offset", 0)
	if offset < 0 {
		offset = 0
	}

	where, args := "", []any{}
	if q != "" {
		where = ` WHERE email LIKE ? OR nick LIKE ?`
		args = append(args, "%"+q+"%", "%"+q+"%")
	}
	var total int64
	if err := s.Store.DB.QueryRow(`SELECT COUNT(*) FROM users`+where, args...).Scan(&total); err != nil {
		fail(w, http.StatusInternalServerError, "读取用户失败")
		return
	}

	rows, err := s.Store.DB.Query(
		`SELECT id, email, nick, created_at, last_seen, last_seen_at, points, tickets, banned FROM users`+where+
			` ORDER BY id DESC LIMIT ? OFFSET ?`,
		append(args, limit, offset)...,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取用户失败")
		return
	}
	items := []adminUserItem{}
	now := time.Now().Unix()
	for rows.Next() {
		var (
			it       adminUserItem
			lastSeen int64
			banned   int
		)
		if err := rows.Scan(&it.ID, &it.Email, &it.Nick, &it.CreatedAt, &it.LastSeen, &lastSeen,
			&it.Points, &it.Tickets, &banned); err != nil {
			rows.Close()
			fail(w, http.StatusInternalServerError, "读取用户失败")
			return
		}
		it.Nick = svcNickOrDefault(it.Email, it.Nick)
		it.Avatar = svcAvatar(it.Email)
		it.Banned = banned != 0
		it.Online = onlineAt(lastSeen, now)
		items = append(items, it)
	}
	rows.Close()

	agents := map[int64]struct {
		sortOrder int64
	}{}
	if arows, err := s.Store.DB.Query(`SELECT user_id, sort_order FROM service_agents`); err == nil {
		for arows.Next() {
			var (
				id int64
				f  struct {
					sortOrder int64
				}
			)
			if arows.Scan(&id, &f.sortOrder) == nil {
				agents[id] = f
			}
		}
		arows.Close()
	}
	for i := range items {
		if f, ok := agents[items[i].ID]; ok {
			items[i].IsAgent = true
			items[i].SortOrder = f.sortOrder
		}
	}

	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "items": items, "total": total})
}

func (s *Server) adminPatchUser(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	var in struct {
		Nick    *string `json:"nick"`
		Points  *int64  `json:"points"`
		Tickets *int64  `json:"tickets"`
		Banned  *bool   `json:"banned"`
	}
	if !svcDecode(w, r, &in) {
		return
	}

	sets := []string{}
	args := []any{}
	if in.Nick != nil {
		sets = append(sets, "nick = ?")
		args = append(args, truncRunes(strings.TrimSpace(*in.Nick), 16))
	}
	if in.Points != nil {
		if *in.Points < 0 {
			fail(w, http.StatusUnprocessableEntity, "积分不能为负")
			return
		}
		sets = append(sets, "points = ?")
		args = append(args, *in.Points)
	}
	if in.Tickets != nil {
		if *in.Tickets < 0 {
			fail(w, http.StatusUnprocessableEntity, "抽奖券不能为负")
			return
		}
		sets = append(sets, "tickets = ?")
		args = append(args, *in.Tickets)
	}
	if in.Banned != nil {
		sets = append(sets, "banned = ?")
		args = append(args, boolInt(*in.Banned))
	}
	if len(sets) == 0 {
		fail(w, http.StatusUnprocessableEntity, "没有要修改的字段")
		return
	}

	res, err := s.Store.DB.Exec(`UPDATE users SET `+strings.Join(sets, ", ")+` WHERE id = ?`, append(args, id)...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "用户不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminDeleteUser(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	tx, err := s.Store.DB.Begin()
	if err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	defer tx.Rollback()
	for _, q := range []string{
		`DELETE FROM user_tokens WHERE user_id = ?`,
		`DELETE FROM service_agents WHERE user_id = ?`,
	} {
		if _, err := tx.Exec(q, id); err != nil {
			fail(w, http.StatusInternalServerError, "删除失败")
			return
		}
	}
	res, err := tx.Exec(`DELETE FROM users WHERE id = ?`, id)
	if err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "用户不存在")
		return
	}
	if err := tx.Commit(); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminResetPassword(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	var in struct {
		Password string `json:"password"`
	}
	if !svcDecode(w, r, &in) {
		return
	}
	pwd := strings.TrimSpace(in.Password)
	if len(pwd) < 6 {
		fail(w, http.StatusBadRequest, "密码至少 6 位")
		return
	}
	res, err := s.Store.DB.Exec(`UPDATE users SET pwd_hash = ? WHERE id = ?`, hashPwd(pwd, ""), id)
	if err != nil {
		fail(w, http.StatusInternalServerError, "重置失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "用户不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func boolInt(b bool) int {
	if b {
		return 1
	}
	return 0
}
