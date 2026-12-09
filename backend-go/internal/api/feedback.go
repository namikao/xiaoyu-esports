package api

import (
	"net/http"
	"strings"
)

type feedbackRow struct {
	ID         int64  `json:"id"`
	DeviceID   string `json:"device_id"`
	AppVersion string `json:"app_version"`
	Category   string `json:"category"`
	Contact    string `json:"contact"`
	Content    string `json:"content"`
	Status     string `json:"status"`
	Reply      string `json:"reply"`
	CreatedAt  string `json:"created_at"`
	UpdatedAt  string `json:"updated_at"`
}

func (s *Server) submitFeedback(w http.ResponseWriter, r *http.Request) {
	var in struct {
		DeviceID   string  `json:"device_id"`
		AppVersion string  `json:"app_version"`
		Category   *string `json:"category"`
		Contact    string  `json:"contact"`
		Content    string  `json:"content"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	if _, msg := trimBounded(in.Content, "反馈内容", 1, 4000); msg != "" {
		fail(w, http.StatusUnprocessableEntity, msg)
		return
	}
	category := "其他"
	if in.Category != nil {
		category = *in.Category
	}
	t := nowISO()
	res, err := s.Store.DB.Exec(
		`INSERT INTO feedback(device_id, app_version, category, contact, content, status, created_at, updated_at)
		 VALUES (?,?,?,?,?,'open',?,?)`,
		in.DeviceID, in.AppVersion, category, in.Contact, in.Content, t, t,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "提交失败")
		return
	}
	id, _ := res.LastInsertId()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "id": id})
}

func (s *Server) adminListFeedback(w http.ResponseWriter, r *http.Request) {
	q := `SELECT id, device_id, app_version, category, contact, content, status, reply, created_at, updated_at FROM feedback`
	var args []any
	if st := r.URL.Query().Get("status"); st != "" {
		q += ` WHERE status=?`
		args = append(args, st)
	}
	q += ` ORDER BY id DESC LIMIT 300`
	rows, err := s.Store.DB.Query(q, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取反馈失败")
		return
	}
	defer rows.Close()
	items := []feedbackRow{}
	for rows.Next() {
		var f feedbackRow
		if err := rows.Scan(&f.ID, &f.DeviceID, &f.AppVersion, &f.Category, &f.Contact,
			&f.Content, &f.Status, &f.Reply, &f.CreatedAt, &f.UpdatedAt); err != nil {
			fail(w, http.StatusInternalServerError, "读取反馈失败")
			return
		}
		items = append(items, f)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) adminPatchFeedback(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	var in struct {
		Status *string `json:"status"`
		Reply  *string `json:"reply"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	var sets []string
	var args []any
	if in.Status != nil {
		sets = append(sets, "status=?")
		args = append(args, *in.Status)
	}
	if in.Reply != nil {
		sets = append(sets, "reply=?")
		args = append(args, *in.Reply)
	}
	if len(sets) == 0 {
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
		return
	}
	sets = append(sets, "updated_at=?")
	args = append(args, nowISO(), id)
	if _, err := s.Store.DB.Exec(
		"UPDATE feedback SET "+strings.Join(sets, ", ")+" WHERE id=?", args...,
	); err != nil {
		fail(w, http.StatusInternalServerError, "保存反馈失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}
