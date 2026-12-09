package api

import (
	"database/sql"
	"net/http"
	"strconv"
)

type publicAnnouncement struct {
	ID        int64  `json:"id"`
	Title     string `json:"title"`
	Summary   string `json:"summary"`
	Content   string `json:"content"`
	Pinned    int    `json:"pinned"`
	CreatedAt string `json:"created_at"`
}

type announcement struct {
	ID        int64  `json:"id"`
	Title     string `json:"title"`
	Summary   string `json:"summary"`
	Content   string `json:"content"`
	Published int    `json:"published"`
	Pinned    int    `json:"pinned"`
	CreatedAt string `json:"created_at"`
	UpdatedAt string `json:"updated_at"`
}

func (s *Server) listAnnouncements(w http.ResponseWriter, r *http.Request) {
	limit := 20
	if v := r.URL.Query().Get("limit"); v != "" {
		if n, err := strconv.Atoi(v); err == nil {
			limit = n
		}
	}
	if limit < 1 {
		limit = 1
	}
	if limit > 100 {
		limit = 100
	}
	rows, err := s.Store.DB.Query(
		`SELECT id, title, summary, content, pinned, created_at FROM announcements
		 WHERE published=1 ORDER BY pinned DESC, id DESC LIMIT ?`, limit)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取公告失败")
		return
	}
	defer rows.Close()
	items := []publicAnnouncement{}
	for rows.Next() {
		var a publicAnnouncement
		if err := rows.Scan(&a.ID, &a.Title, &a.Summary, &a.Content, &a.Pinned, &a.CreatedAt); err != nil {
			fail(w, http.StatusInternalServerError, "读取公告失败")
			return
		}
		items = append(items, a)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) latestAnnouncement(w http.ResponseWriter, r *http.Request) {
	var a publicAnnouncement
	err := s.Store.DB.QueryRow(
		`SELECT id, title, summary, content, pinned, created_at FROM announcements
		 WHERE published=1 ORDER BY pinned DESC, id DESC LIMIT 1`,
	).Scan(&a.ID, &a.Title, &a.Summary, &a.Content, &a.Pinned, &a.CreatedAt)
	if err == sql.ErrNoRows {
		fail(w, http.StatusNotFound, "暂无公告")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取公告失败")
		return
	}
	writeJSON(w, http.StatusOK, a)
}

func (s *Server) adminListAnnouncements(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(
		`SELECT id, title, summary, content, published, pinned, created_at, updated_at
		 FROM announcements ORDER BY pinned DESC, id DESC`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取公告失败")
		return
	}
	defer rows.Close()
	items := []announcement{}
	for rows.Next() {
		var a announcement
		if err := rows.Scan(&a.ID, &a.Title, &a.Summary, &a.Content, &a.Published, &a.Pinned, &a.CreatedAt, &a.UpdatedAt); err != nil {
			fail(w, http.StatusInternalServerError, "读取公告失败")
			return
		}
		items = append(items, a)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

type announcementIn struct {
	Title     string `json:"title"`
	Summary   string `json:"summary"`
	Content   string `json:"content"`
	Published *bool  `json:"published"`
	Pinned    *bool  `json:"pinned"`
}

func b2i(b bool) int {
	if b {
		return 1
	}
	return 0
}

func (in *announcementIn) read(r *http.Request) string {
	if err := readJSON(r, in); err != nil {
		return "请求格式不对"
	}
	if _, msg := trimBounded(in.Title, "标题", 1, 120); msg != "" {
		return msg
	}
	return ""
}

func (s *Server) adminCreateAnnouncement(w http.ResponseWriter, r *http.Request) {
	var in announcementIn
	if msg := in.read(r); msg != "" {
		fail(w, http.StatusUnprocessableEntity, msg)
		return
	}
	t := nowISO()
	res, err := s.Store.DB.Exec(
		`INSERT INTO announcements(title, summary, content, published, pinned, created_at, updated_at)
		 VALUES (?,?,?,?,?,?,?)`,
		in.Title, in.Summary, in.Content, b2i(boolPtr(in.Published, true)), b2i(boolPtr(in.Pinned, false)), t, t,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存公告失败")
		return
	}
	id, _ := res.LastInsertId()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "id": id})
}

func (s *Server) adminUpdateAnnouncement(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	var in announcementIn
	if msg := in.read(r); msg != "" {
		fail(w, http.StatusUnprocessableEntity, msg)
		return
	}
	res, err := s.Store.DB.Exec(
		`UPDATE announcements SET title=?, summary=?, content=?, published=?, pinned=?, updated_at=?
		 WHERE id=?`,
		in.Title, in.Summary, in.Content, b2i(boolPtr(in.Published, true)), b2i(boolPtr(in.Pinned, false)), nowISO(), id,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存公告失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "公告不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminDeleteAnnouncement(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM announcements WHERE id=?`, id); err != nil {
		fail(w, http.StatusInternalServerError, "删除公告失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}
