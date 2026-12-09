package api

import (
	"crypto/rand"
	"database/sql"
	"encoding/hex"
	"fmt"
	"io"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strings"
)

const maxSOBytes = 80 * 1024 * 1024
const maxAPKBytes = 200 * 1024 * 1024

type moduleRow struct {
	ID          int64  `json:"id"`
	Title       string `json:"title"`
	Description string `json:"description"`
	Badge       int    `json:"badge"`
	Online      int    `json:"online"`
	SortOrder   int    `json:"sort_order"`
	Published   int    `json:"published"`
	CreatedAt   string `json:"created_at"`
	UpdatedAt   string `json:"updated_at"`
	SOName      string `json:"so_name"`
	SOStored    string `json:"so_stored"`
	APKStored   string `json:"apk_stored"`
	HasSO       bool   `json:"has_so"`
	SOSize      int64  `json:"so_size"`
}

const moduleCols = `id, title, description, badge, online, sort_order, published,
	created_at, updated_at, so_name, so_stored, apk_stored`

func scanModule(sc interface{ Scan(...any) error }) (moduleRow, error) {
	var m moduleRow
	err := sc.Scan(&m.ID, &m.Title, &m.Description, &m.Badge, &m.Online, &m.SortOrder,
		&m.Published, &m.CreatedAt, &m.UpdatedAt, &m.SOName, &m.SOStored, &m.APKStored)
	return m, err
}

func (s *Server) soFile(m moduleRow) string {
	p := storedPath(s.SoDir, m.SOStored)
	if fileExists(p) {
		return p
	}
	return ""
}

func (s *Server) apkFile(m moduleRow) string {
	p := storedPath(s.ApkDir, m.APKStored)
	if fileExists(p) {
		return p
	}
	return ""
}

// ---- 公开：App Start 页 ----

type publicModule struct {
	ID          int64  `json:"id"`
	Title       string `json:"title"`
	Description string `json:"description"`
	Badge       int    `json:"badge"`
	Online      bool   `json:"online"`
	HasSO       bool   `json:"has_so"`
	SOName      string `json:"so_name"`
	SOURL       string `json:"so_url"`
	SOSize      int64  `json:"so_size"`
	HasAPK      bool   `json:"has_apk"`
	APKURL      string `json:"apk_url"`
	APKSize     int64  `json:"apk_size"`
	ModulePkg   string `json:"module_pkg"`
}

func (s *Server) publicModule(m moduleRow) publicModule {
	so := s.soFile(m)
	apk := s.apkFile(m)
	out := publicModule{
		ID:          m.ID,
		Title:       m.Title,
		Description: m.Description,
		Badge:       m.Badge,
		Online:      m.Online != 0,
		HasSO:       so != "",
		HasAPK:      apk != "",
	}
	if so != "" {
		out.SOName = m.SOName
		out.SOURL = fmt.Sprintf("/api/v1/start/modules/%d/so", m.ID)
		out.SOSize = fileSize(so)
	}
	if apk != "" {
		out.APKURL = fmt.Sprintf("/api/v1/start/modules/%d/apk", m.ID)
		out.APKSize = fileSize(apk)
		out.ModulePkg = modulePkg
	}
	return out
}

func (s *Server) publicListModules(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(`SELECT ` + moduleCols + ` FROM start_modules
		WHERE published=1 ORDER BY sort_order ASC, id ASC`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
	defer rows.Close()
	items := []publicModule{}
	for rows.Next() {
		m, err := scanModule(rows)
		if err != nil {
			fail(w, http.StatusInternalServerError, "读取模块失败")
			return
		}
		items = append(items, s.publicModule(m))
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (s *Server) publicDownloadSO(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanModule(s.Store.DB.QueryRow(`SELECT `+moduleCols+` FROM start_modules WHERE id=?`, id))
	if err == sql.ErrNoRows || (err == nil && m.Published == 0) {
		fail(w, http.StatusNotFound, "模块不存在或未发布")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
	p := s.soFile(m)
	if p == "" {
		fail(w, http.StatusNotFound, "这个模块还没上传 SO")
		return
	}
	name := strings.TrimSpace(m.SOName)
	if name == "" {
		name = filepath.Base(p)
	}
	if !strings.HasSuffix(strings.ToLower(name), ".so") {
		name += ".so"
	}
	w.Header().Set("Content-Type", "application/octet-stream")
	w.Header().Set("Content-Disposition", mime.FormatMediaType("attachment", map[string]string{"filename": name}))
	http.ServeFile(w, r, p)
}

func (s *Server) publicDownloadAPK(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanModule(s.Store.DB.QueryRow(`SELECT `+moduleCols+` FROM start_modules WHERE id=?`, id))
	if err == sql.ErrNoRows || (err == nil && m.Published == 0) {
		fail(w, http.StatusNotFound, "模块不存在或未发布")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
	p := s.apkFile(m)
	if p == "" {
		fail(w, http.StatusNotFound, "这个模块还没生成安装包，请后台重新上传 SO")
		return
	}
	soBase := strings.SplitN(orDefault(m.SOName, "module"), ".", 2)[0]
	name := fmt.Sprintf("211mod_%d_%s.apk", m.ID, soBase)
	w.Header().Set("Content-Type", "application/vnd.android.package-archive")
	w.Header().Set("Content-Disposition", mime.FormatMediaType("attachment", map[string]string{"filename": name}))
	http.ServeFile(w, r, p)
}

func orDefault(s, def string) string {
	if strings.TrimSpace(s) == "" {
		return def
	}
	return s
}

// ---- 管理：模块 CRUD ----

func (s *Server) adminListModules(w http.ResponseWriter, r *http.Request) {
	rows, err := s.Store.DB.Query(`SELECT ` + moduleCols + ` FROM start_modules ORDER BY sort_order ASC, id ASC`)
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
	defer rows.Close()
	items := []moduleRow{}
	for rows.Next() {
		m, err := scanModule(rows)
		if err != nil {
			fail(w, http.StatusInternalServerError, "读取模块失败")
			return
		}
		m.HasSO = s.soFile(m) != ""
		m.SOSize = fileSize(s.soFile(m))
		items = append(items, m)
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

type moduleIn struct {
	Title       string `json:"title"`
	Description string `json:"description"`
	Badge       int    `json:"badge"`
	Online      *bool  `json:"online"`
	SortOrder   int    `json:"sort_order"`
	Published   *bool  `json:"published"`
}

func (in *moduleIn) read(r *http.Request) string {
	if err := readJSON(r, in); err != nil {
		return "请求格式不对"
	}
	in.Title = strings.TrimSpace(in.Title)
	in.Description = strings.TrimSpace(in.Description)
	if _, msg := trimBounded(in.Title, "标题", 1, 80); msg != "" {
		return msg
	}
	if _, msg := trimBounded(in.Description, "描述", 0, 400); msg != "" {
		return msg
	}
	if in.Badge < 0 || in.Badge > 999999 {
		return "badge 超出范围"
	}
	if in.SortOrder < 0 || in.SortOrder > 99999 {
		return "sort_order 超出范围"
	}
	return ""
}

func (s *Server) adminCreateModule(w http.ResponseWriter, r *http.Request) {
	var in moduleIn
	if msg := in.read(r); msg != "" {
		fail(w, http.StatusUnprocessableEntity, msg)
		return
	}
	t := nowISO()
	res, err := s.Store.DB.Exec(
		`INSERT INTO start_modules(title, description, badge, online, sort_order, published, created_at, updated_at)
		 VALUES (?,?,?,?,?,?,?,?)`,
		in.Title, in.Description, in.Badge, b2i(boolPtr(in.Online, true)),
		in.SortOrder, b2i(boolPtr(in.Published, true)), t, t,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存模块失败")
		return
	}
	id, _ := res.LastInsertId()
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "id": id})
}

func (s *Server) adminUpdateModule(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	var in moduleIn
	if msg := in.read(r); msg != "" {
		fail(w, http.StatusUnprocessableEntity, msg)
		return
	}
	res, err := s.Store.DB.Exec(
		`UPDATE start_modules SET title=?, description=?, badge=?, online=?, sort_order=?, published=?, updated_at=?
		 WHERE id=?`,
		in.Title, in.Description, in.Badge, b2i(boolPtr(in.Online, true)),
		in.SortOrder, b2i(boolPtr(in.Published, true)), nowISO(), id,
	)
	if err != nil {
		fail(w, http.StatusInternalServerError, "保存模块失败")
		return
	}
	if n, _ := res.RowsAffected(); n == 0 {
		fail(w, http.StatusNotFound, "模块不存在")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

func (s *Server) adminDeleteModule(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanModule(s.Store.DB.QueryRow(`SELECT `+moduleCols+` FROM start_modules WHERE id=?`, id))
	if err == nil {
		for _, p := range []string{s.soFile(m), s.apkFile(m)} {
			if p != "" {
				_ = os.Remove(p)
			}
		}
	}
	if _, err := s.Store.DB.Exec(`DELETE FROM start_modules WHERE id=?`, id); err != nil {
		fail(w, http.StatusInternalServerError, "删除模块失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// ---- 管理：SO / APK 上传 ----

var unsafeNameRe = regexp.MustCompile(`[^\p{L}\p{N}_.-]+`)

// safeSODisplayName 对应 Python 的 _safe_so_display_name。
func safeSODisplayName(raw, fallback string) string {
	name := filepath.Base(strings.TrimSpace(raw))
	name = unsafeNameRe.ReplaceAllString(name, "_")
	name = strings.Trim(name, "._")
	if name == "" {
		name = fallback
	}
	if !strings.HasSuffix(strings.ToLower(name), ".so") {
		name += ".so"
	}
	r := []rune(name)
	if len(r) > 120 {
		name = string(r[:120])
	}
	return name
}

func randHex(n int) string {
	b := make([]byte, n)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

// readUpload 读 multipart 的 file 字段，超限时返回 errTooLarge。
var errTooLarge = fmt.Errorf("too large")

func readUpload(w http.ResponseWriter, r *http.Request, max int64) ([]byte, string, error) {
	r.Body = http.MaxBytesReader(w, r.Body, max+1<<20)
	if err := r.ParseMultipartForm(8 << 20); err != nil {
		return nil, "", errTooLarge
	}
	f, hdr, err := r.FormFile("file")
	if err != nil {
		return nil, "", err
	}
	defer f.Close()
	raw, err := io.ReadAll(io.LimitReader(f, max+1))
	if err != nil {
		return nil, "", err
	}
	if int64(len(raw)) > max {
		return nil, "", errTooLarge
	}
	return raw, hdr.Filename, nil
}

// adminUploadModuleSO 保存 .so 并更新模块。
// shortcut: Python 会在上传后重建「含全部 SO」的共享 APK；Go 版暂不打包 APK
// （需要移植 module_apk.py 的签名逻辑），只保存 SO 并返回现有 APK 大小。
func (s *Server) adminUploadModuleSO(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanModule(s.Store.DB.QueryRow(`SELECT `+moduleCols+` FROM start_modules WHERE id=?`, id))
	if err == sql.ErrNoRows {
		fail(w, http.StatusNotFound, "模块不存在")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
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
	if err := os.MkdirAll(s.SoDir, 0o755); err != nil {
		fail(w, http.StatusInternalServerError, "保存 SO 失败")
		return
	}
	display := safeSODisplayName(filename, orDefault(m.Title, "module")+".so")
	stored := fmt.Sprintf("%d_%s.so", id, randHex(8))
	dest := storedPath(s.SoDir, stored)
	if err := os.WriteFile(dest, raw, 0o644); err != nil {
		fail(w, http.StatusInternalServerError, "保存 SO 失败")
		return
	}
	old := s.soFile(m)
	if _, err := s.Store.DB.Exec(
		`UPDATE start_modules SET so_name=?, so_stored=?, updated_at=? WHERE id=?`,
		display, stored, nowISO(), id,
	); err != nil {
		_ = os.Remove(dest)
		fail(w, http.StatusInternalServerError, "保存 SO 失败")
		return
	}
	if old != "" && old != dest {
		_ = os.Remove(old)
	}
	var soN int
	_ = s.Store.DB.QueryRow(`SELECT COUNT(*) FROM start_modules WHERE so_stored != ''`).Scan(&soN)
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":           true,
		"so_name":      display,
		"so_size":      len(raw),
		"apk_size":     fileSize(s.apkFile(m)),
		"apk_so_count": soN,
		"module_pkg":   modulePkg,
		"hint":         "模块包内含全部已上传 SO，安装一次即可切换使用",
	})
}

// adminUploadModuleAPK 直接接收现成 APK（Go 版不生成 APK，供外部构建产物上传）。
func (s *Server) adminUploadModuleAPK(w http.ResponseWriter, r *http.Request) {
	id, ok := pathID(w, r)
	if !ok {
		return
	}
	m, err := scanModule(s.Store.DB.QueryRow(`SELECT `+moduleCols+` FROM start_modules WHERE id=?`, id))
	if err == sql.ErrNoRows {
		fail(w, http.StatusNotFound, "模块不存在")
		return
	}
	if err != nil {
		fail(w, http.StatusInternalServerError, "读取模块失败")
		return
	}
	raw, _, err := readUpload(w, r, maxAPKBytes)
	if err == errTooLarge {
		fail(w, http.StatusBadRequest, "APK 太大了（上限 200MB）")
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
	if err := os.MkdirAll(s.ApkDir, 0o755); err != nil {
		fail(w, http.StatusInternalServerError, "保存 APK 失败")
		return
	}
	stored := fmt.Sprintf("%d_%s.apk", id, randHex(8))
	dest := storedPath(s.ApkDir, stored)
	if err := os.WriteFile(dest, raw, 0o644); err != nil {
		fail(w, http.StatusInternalServerError, "保存 APK 失败")
		return
	}
	old := s.apkFile(m)
	if _, err := s.Store.DB.Exec(
		`UPDATE start_modules SET apk_stored=?, updated_at=? WHERE id=?`, stored, nowISO(), id,
	); err != nil {
		_ = os.Remove(dest)
		fail(w, http.StatusInternalServerError, "保存 APK 失败")
		return
	}
	if old != "" && old != dest {
		_ = os.Remove(old)
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":         true,
		"apk_size":   len(raw),
		"module_pkg": modulePkg,
	})
}
