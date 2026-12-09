package console

import (
	"crypto/sha256"
	"encoding/hex"
	"io"
	"net/http"
	"strings"
)

// uploadAPK 只把包传到对象存储 xiaoyu/apk/，发布版本信息仍由 8080 的配置接口管。
func (s *Server) uploadAPK(w http.ResponseWriter, r *http.Request) {
	part, err := filePart(r)
	if err != nil {
		fail(w, http.StatusBadRequest, "上传内容解析失败")
		return
	}
	defer part.Close()

	if !strings.HasSuffix(strings.ToLower(part.FileName()), ".apk") {
		fail(w, http.StatusBadRequest, "只支持 .apk")
		return
	}
	if s.cfg.S3Key == "" || s.cfg.S3Secret == "" {
		fail(w, http.StatusInternalServerError, "对象存储没配置")
		return
	}
	data, err := io.ReadAll(io.LimitReader(part, maxAPK+1))
	if err != nil {
		fail(w, http.StatusBadRequest, "读取上传内容失败")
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

	sum := sha256.Sum256(data)
	skey := "xiaoyu/apk/xiaoyu-" + hex.EncodeToString(sum[:])[:12] + ".apk"
	if err := s.putObject(r.Context(), skey, "application/vnd.android.package-archive", data); err != nil {
		fail(w, http.StatusBadGateway, "上传对象存储失败："+err.Error())
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "url": s.objectURL(skey), "size": len(data)})
}
