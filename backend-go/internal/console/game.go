package console

import (
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"io"
	"net/http"
	"strings"
)

// uploadGameAPK 手动上传游戏包兜底蓝奏挂了的情况：
// 文件进对象存储 xiaoyu/game/<app>/，再回调 8080 记一条 source=manual 的版本行。
func (s *Server) uploadGameAPK(w http.ResponseWriter, r *http.Request) {
	mr, err := r.MultipartReader()
	if err != nil {
		fail(w, http.StatusBadRequest, "上传内容解析失败")
		return
	}
	fields := map[string]string{}
	var fileName string
	var data []byte
	for {
		part, err := mr.NextPart()
		if err == io.EOF {
			break
		}
		if err != nil {
			fail(w, http.StatusBadRequest, "上传内容解析失败")
			return
		}
		if part.FormName() == "file" {
			fileName = part.FileName()
			data, err = io.ReadAll(io.LimitReader(part, maxAPK+1))
			part.Close()
			if err != nil {
				fail(w, http.StatusBadRequest, "读取上传内容失败")
				return
			}
			continue
		}
		b, _ := io.ReadAll(io.LimitReader(part, 1<<10))
		name := part.FormName()
		part.Close()
		fields[name] = strings.TrimSpace(string(b))
	}

	app := fields["app"]
	if app != "bob" && app != "poxiao" {
		fail(w, http.StatusBadRequest, "app 只支持 bob / poxiao")
		return
	}
	if !strings.HasSuffix(strings.ToLower(fileName), ".apk") {
		fail(w, http.StatusBadRequest, "只支持 .apk")
		return
	}
	if len(data) > maxAPK {
		fail(w, http.StatusRequestEntityTooLarge, "APK 太大了，300MB 以内")
		return
	}
	if len(data) < 10_000 {
		fail(w, http.StatusBadRequest, "文件太小，不像 APK")
		return
	}
	if s.cfg.S3Key == "" || s.cfg.S3Secret == "" {
		fail(w, http.StatusInternalServerError, "对象存储没配置")
		return
	}

	sum := sha256.Sum256(data)
	sha := hex.EncodeToString(sum[:])[:12]
	skey := "xiaoyu/game/" + app + "/" + sha + ".apk"
	if err := s.putObject(r.Context(), skey, "application/vnd.android.package-archive", data); err != nil {
		fail(w, http.StatusBadGateway, "上传对象存储失败："+err.Error())
		return
	}

	// name 是控制台填的版本名，没填就用文件名
	name := fields["name"]
	if name == "" {
		name = fields["version"]
	}
	if name == "" {
		name = fileName
	}
	body := map[string]any{
		"app":         app,
		"key":         "manual-" + sha,
		"name":        name,
		"size":        len(data),
		"url":         s.objectURL(skey),
		"stored_name": safeName(fileName, sha+".apk"),
	}
	code, err := s.upstreamJSON(http.MethodPost, "/api/admin/game/manual", body, nil)
	if err != nil || code != http.StatusOK {
		fail(w, http.StatusBadGateway, "对象已上传，但写入版本列表失败："+errText(err, code))
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "item": body})
}

// deleteGameVersion 删 8080 里的 manual 行，顺手删对象存储里的包。
// 蓝奏项不能从这里删（它归「抓取最新」管）。
func (s *Server) deleteGameVersion(w http.ResponseWriter, r *http.Request) {
	key := r.PathValue("key")
	query := "?app=" + r.URL.Query().Get("app")
	var out struct {
		URL string `json:"url"`
	}
	code, err := s.upstreamJSON(http.MethodDelete,
		"/api/admin/game/versions/"+key+query, nil, &out)
	if err != nil || code != http.StatusOK {
		fail(w, http.StatusBadGateway, "删除失败："+errText(err, code))
		return
	}
	if out.URL != "" && strings.HasPrefix(out.URL, s.cfg.PublicBase+"/") {
		s.deleteObject(r.Context(), strings.TrimPrefix(out.URL, s.cfg.PublicBase+"/"))
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// upstreamJSON 带 X-Service-Key 调 8080 管理接口，把响应解到 out（可为 nil）。
func (s *Server) upstreamJSON(method, path string, in any, out any) (int, error) {
	var body io.Reader
	if in != nil {
		b, err := json.Marshal(in)
		if err != nil {
			return 0, err
		}
		body = bytes.NewReader(b)
	}
	req, err := http.NewRequest(method, s.cfg.Upstream+path, body)
	if err != nil {
		return 0, err
	}
	req.Header.Set("Content-Type", "application/json")
	if s.cfg.ServiceKey != "" {
		req.Header.Set("X-Service-Key", s.cfg.ServiceKey)
	}
	resp, err := s.proxy.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	if out != nil {
		_ = json.NewDecoder(resp.Body).Decode(out)
	}
	return resp.StatusCode, nil
}

func errText(err error, code int) string {
	if err != nil {
		return err.Error()
	}
	return "HTTP " + http.StatusText(code)
}
