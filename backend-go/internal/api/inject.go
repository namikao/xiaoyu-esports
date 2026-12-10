package api

import (
	"crypto/sha256"
	"database/sql"
	"encoding/binary"
	"encoding/hex"
	"fmt"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

// 注入库：运营上传各项目的 .so，App 按 project 拉列表、按 id 下载。
// 文件走本地磁盘（INJECT_DIR，默认 data/inject），不走对象存储。

const injectTargetPkg = "com.ztgame.bob"
const injectABI = "arm64-v8a"

type injectRow struct {
	ID          int64  `json:"id"`
	Project     string `json:"project"`
	Name        string `json:"name"`
	Version     string `json:"version"`
	VersionCode int64  `json:"version_code"`
	ABI         string `json:"abi"`
	Entry       string `json:"entry"`
	TargetPkg   string `json:"target_pkg"`
	FileName    string `json:"file_name"`
	StoredName  string `json:"stored_name"`
	Size        int64  `json:"size"`
	SHA256      string `json:"sha256"`
	Enabled     int    `json:"enabled"`
	Notes       string `json:"notes"`
	CreatedAt   string `json:"created_at"`
	UpdatedAt   string `json:"updated_at"`
	URL         string `json:"url,omitempty"`
	Missing     bool   `json:"missing,omitempty"`
}

const injectCols = `id, project, name, version, version_code, abi, entry, target_pkg,
	file_name, stored_name, size, sha256, enabled, notes, created_at, updated_at`

func scanInject(sc interface{ Scan(...any) error }) (injectRow, error) {
	var m injectRow
	err := sc.Scan(&m.ID, &m.Project, &m.Name, &m.Version, &m.VersionCode, &m.ABI, &m.Entry,
		&m.TargetPkg, &m.FileName, &m.StoredName, &m.Size, &m.SHA256, &m.Enabled, &m.Notes,
		&m.CreatedAt, &m.UpdatedAt)
	return m, err
}

func injectDownloadURL(id int64) string {
	return fmt.Sprintf("/api/v1/inject/libs/%d/download", id)
}

func (s *Server) injectFile(m injectRow) string {
	p := storedPath(s.InjectDir, m.StoredName)
	if fileExists(p) {
		return p
	}
	return ""
}

// validateInjectSO 校验上传的是 64 位 AArch64 的 ELF。
func validateInjectSO(raw []byte) string {
	if len(raw) < 64 {
		return "SO 文件太小，不是有效的 ELF"
	}
	if string(raw[:4]) != "\x7fELF" {
		return "不是 ELF 文件（magic 对不上）"
	}
	if raw[4] != 2 {
		return "只支持 64 位 SO"
	}
	if m := binary.LittleEndian.Uint16(raw[18:20]); m != 0xB7 {
		return fmt.Sprintf("不是 arm64-v8a 的 SO（e_machine=0x%X）", m)
	}
	return ""
}

func sha256Hex(b []byte) string {
	sum := sha256.Sum256(b)
	return hex.EncodeToString(sum[:])
}

func (s *Server) registerInject(m *http.ServeMux) {
	m.HandleFunc("GET /api/v1/inject/libs", s.publicListInjectLibs)
	m.HandleFunc("GET /api/v1/inject/libs/{id}/download", s.publicDownloadInjectLib)
	m.HandleFunc("GET /api/v1/inject/projects", s.publicInjectProjects)

	m.HandleFunc("GET /api/admin/inject/libs", s.requireAdmin(s.adminListInjectLibs))
	m.HandleFunc("POST /api/admin/inject/libs", s.requireAdmin(s.adminUploadInjectLib))
	m.HandleFunc("PUT /api/admin/inject/libs/{id}", s.requireAdmin(s.adminUpdateInjectLib))
	m.HandleFunc("DELETE /api/admin/inject/libs/{id}", s.requireAdmin(s.adminDeleteInjectLib))
}

// ---- 公开 ----

func (s *Server) publicListInjectLibs(w http.ResponseWriter, r *http.Request) {
	project := strings.TrimSpace(r.URL.Query().Get("project"))
	q := `SELECT ` + injectCols + ` FROM inject_libs WHERE enabled=1`
	args := []any{}
	if project != "" {
		q += ` AND project=?`
		args = append(args, project)
	}
	q += ` ORDER BY created_at DESC, id DESC`

	rows, err := s.Store.DB.Query(q, args...)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取注入库失败")
		return
	}
	defer rows.Close()
	items := []injectRow{}
	for rows.Next() {
		m, err := scanInject(rows)
		if err != nil {
			fail(w, http.StatusInternalServerError, "读取注入库失败")
			return
		}
		m.URL = injectDownloadURL(m.ID)
		m.StoredName = "" // 不把落盘名暴露给客户端
		items = append(items, m)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) publicInjectProjects(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(`SELECT DISTINCT project FROM inject_libs ORDER BY project ASC`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取项目失败")
		return
	}
	defer rows.Close()
	items := []string{}
	for rows.Next() {
		var p string
		if err := rows.Scan(&p); err != nil {
			fail(w, http.StatusInternalServerError, "读取项目失败")
			return
		}
		items = append(items, p)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) publicDownloadInjectLib(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanInject(s.Store.DB.QueryRow(`SELECT `+injectCols+` FROM inject_libs WHERE id=?`, id))
	if err == sql.ErrNoRows || (err == nil && m.Enabled == 0) {
		fail(w, http.StatusNotFound, "注入库不存在或已下架")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取注入库失败")
		return
	}
	p := s.injectFile(m)
	if p == "" {
		fail(w, http.StatusNotFound, "文件已丢失，请重新上传")
		return
	}
	name := orDefault(m.FileName, filepath.Base(p))
	if !strings.HasSuffix(strings.ToLower(name), ".so") {
		name += ".so"
	}
	w.Header().Set("Content-Type", "application/octet-stream")
	w.Header().Set("Content-Disposition", mime.FormatMediaType("attachment", map[string]string{"filename": name}))
	http.ServeFile(w, r, p)
}

// ---- 管理 ----

func (s *Server) adminListInjectLibs(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(`SELECT ` + injectCols + ` FROM inject_libs ORDER BY created_at DESC, id DESC`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取注入库失败")
		return
	}
	defer rows.Close()
	items := []injectRow{}
	for rows.Next() {
		m, err := scanInject(rows)
		if err != nil {
			fail(w, http.StatusInternalServerError, "读取注入库失败")
			return
		}
		m.URL = injectDownloadURL(m.ID)
		m.Missing = s.injectFile(m) == ""
		items = append(items, m)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) adminUploadInjectLib(w http.ResponseWriter, r *http.Request) {
	raw, filename, err := readUpload(w, r, maxSOBytes)
	if err == errTooLarge {
		fail(w, http.StatusBadRequest, "SO 太大了（上限 80MB）")
		return
	}
	if err != nil {
		fail(w, http.StatusBadRequest, "请上传文件字段 file")
		return
	}
	if len(raw) == 0 {
		fail(w, http.StatusBadRequest, "空文件")
		return
	}
	if !strings.HasSuffix(strings.ToLower(filename), ".so") {
		fail(w, http.StatusBadRequest, "只能上传 .so 文件")
		return
	}
	if msg := validateInjectSO(raw); msg != "" {
		fail(w, http.StatusBadRequest, msg)
		return
	}

	project := strings.TrimSpace(r.FormValue("project"))
	name := strings.TrimSpace(r.FormValue("name"))
	version := strings.TrimSpace(r.FormValue("version"))
	entry := strings.TrimSpace(r.FormValue("entry"))
	notes := strings.TrimSpace(r.FormValue("notes"))
	code, _ := strconv.ParseInt(strings.TrimSpace(r.FormValue("version_code")), 10, 64)

	if project == "" || name == "" || version == "" {
		fail(w, http.StatusUnprocessableEntity, "project / name / version 都不能为空")
		return
	}
	if code <= 0 {
		fail(w, http.StatusUnprocessableEntity, "version_code 必须是大于 0 的整数")
		return
	}

	display := safeSODisplayName(filename, name+".so")
	sha := sha256Hex(raw)

	// 带了 id 就是替换这个条目的文件，落盘后删旧文件
	var id int64
	var oldPath string
	if v, _ := strconv.ParseInt(strings.TrimSpace(r.FormValue("id")), 10, 64); v > 0 {
		old, err := scanInject(s.Store.DB.QueryRow(`SELECT `+injectCols+` FROM inject_libs WHERE id=?`, v))
		if err == sql.ErrNoRows {
			fail(w, http.StatusNotFound, "注入库不存在")
			return
		}
		if err != nil {
			fail(w, http.StatusInternalServerError, "读取注入库失败")
			return
		}
		id, oldPath = old.ID, s.injectFile(old)
	} else {
		t := nowISO()
		res, err := s.Store.DB.Exec(
			`INSERT INTO inject_libs(project, name, version, version_code, abi, entry, target_pkg,
				file_name, stored_name, size, sha256, enabled, notes, created_at, updated_at)
			 VALUES (?,?,?,?,?,?,?,?,'',0,'',1,?,?,?)`,
			project, name, version, code, injectABI, entry, injectTargetPkg, display, notes, t, t,
		)
		if err != nil {
			fail(w, http.StatusInternalServerError, "保存注入库失败")
			return
		}
		id, _ = res.LastInsertId()
	}

	if err := os.MkdirAll(s.InjectDir, 0o755); err != nil {
		fail(w, http.StatusInternalServerError, "保存 SO 失败")
		return
	}
	stored := fmt.Sprintf("%d_%s.so", id, randHex(8))
	dest := storedPath(s.InjectDir, stored)
	if err := os.WriteFile(dest, raw, 0o644); err != nil {
		s.Store.DB.Exec(`DELETE FROM inject_libs WHERE id=?`, id)
		fail(w, http.StatusInternalServerError, "保存 SO 失败")
		return
	}
	if _, err := s.Store.DB.Exec(
		`UPDATE inject_libs SET project=?, name=?, version=?, version_code=?, entry=?,
			file_name=?, stored_name=?, size=?, sha256=?, notes=?, updated_at=? WHERE id=?`,
		project, name, version, code, entry, display, stored, len(raw), sha, notes, nowISO(), id,
	); err != nil {
		_ = os.Remove(dest)
		fail(w, http.StatusInternalServerError, "保存注入库失败")
		return
	}
	if oldPath != "" && oldPath != dest {
		_ = os.Remove(oldPath)
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "id": id, "sha256": sha, "size": len(raw), "url": injectDownloadURL(id),
	})
}

func (s *Server) adminUpdateInjectLib(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanInject(s.Store.DB.QueryRow(`SELECT `+injectCols+` FROM inject_libs WHERE id=?`, id))
	if err == sql.ErrNoRows {
		fail(w, http.StatusNotFound, "注入库不存在")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取注入库失败")
		return
	}
	var in struct {
		Enabled     *bool   `json:"enabled"`
		Version     *string `json:"version"`
		VersionCode *int64  `json:"version_code"`
		Notes       *string `json:"notes"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	if in.Enabled != nil {
		m.Enabled = b2i(*in.Enabled)
	}
	if in.Version != nil {
		if strings.TrimSpace(*in.Version) == "" {
			fail(w, http.StatusUnprocessableEntity, "version 不能为空")
			return
		}
		m.Version = strings.TrimSpace(*in.Version)
	}
	if in.VersionCode != nil {
		if *in.VersionCode <= 0 {
			fail(w, http.StatusUnprocessableEntity, "version_code 必须是大于 0 的整数")
			return
		}
		m.VersionCode = *in.VersionCode
	}
	if in.Notes != nil {
		m.Notes = strings.TrimSpace(*in.Notes)
	}
	if _, err := s.Store.DB.Exec(
		`UPDATE inject_libs SET enabled=?, version=?, version_code=?, notes=?, updated_at=? WHERE id=?`,
		m.Enabled, m.Version, m.VersionCode, m.Notes, nowISO(), id,
	); err != nil {
		fail(w, http.StatusInternalServerError, "保存注入库失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminDeleteInjectLib(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	if m, err := scanInject(s.Store.DB.QueryRow(`SELECT `+injectCols+` FROM inject_libs WHERE id=?`, id)); err == nil {
		if p := s.injectFile(m); p != "" {
			_ = os.Remove(p)
		}
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM inject_libs WHERE id=?`, id); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}
