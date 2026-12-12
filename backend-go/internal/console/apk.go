package console

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"encoding/xml"
	"errors"
	"io"
	"net/http"
	"strings"
)

// appPackage 版本更新页只收本 App 的包，别把别的 APK 或随便一个二进制传上来。
const appPackage = "com.xiaoyu.dj"

// validateAPK 挡住「改个 .apk 后缀就上传」：必须是 ZIP、必须有 AndroidManifest.xml，
// 能解析出 package 时必须是本 App。（2026-12-10 有人把 19MB 的 Go 服务器二进制传上来过）
func validateAPK(data []byte) error {
	if len(data) < 4 || !bytes.Equal(data[:4], []byte{'P', 'K', 0x03, 0x04}) {
		return errors.New("不是有效的 APK（文件不是 ZIP 包）")
	}
	zr, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
	if err != nil {
		return errors.New("不是有效的 APK（ZIP 结构损坏）")
	}
	var manifest []byte
	for _, f := range zr.File {
		if f.Name != "AndroidManifest.xml" {
			continue
		}
		rc, err := f.Open()
		if err != nil {
			return errors.New("读取 AndroidManifest.xml 失败")
		}
		manifest, err = io.ReadAll(io.LimitReader(rc, 1<<20))
		_ = rc.Close()
		if err != nil {
			return errors.New("读取 AndroidManifest.xml 失败")
		}
		break
	}
	if len(manifest) == 0 {
		return errors.New("不是有效的 APK（缺少 AndroidManifest.xml）")
	}
	if ok, checked := manifestIsOurPackage(manifest); checked && !ok {
		return errors.New("不是小雨电竞的安装包（package 不是 " + appPackage + "）")
	}
	return nil
}

// manifestIsOurPackage 只在能判断时给出 checked=true。
// 二进制 AXML 的字符串池可能是 UTF-8 也可能是 UTF-16LE（AGP 目前写 UTF-16LE），两种都查；
// 文本清单交给 encoding/xml。都判断不了就不拦（只保留前面两条硬校验）。
// shortcut: 识别不了非常规编码的清单，只做 ZIP + AndroidManifest 存在性校验。
func manifestIsOurPackage(manifest []byte) (ok, checked bool) {
	if trimmed := bytes.TrimLeft(manifest, " \t\r\n"); bytes.HasPrefix(trimmed, []byte("<?xml")) {
		var m struct {
			Package string `xml:"package,attr"`
		}
		if err := xml.Unmarshal(manifest, &m); err != nil || m.Package == "" {
			return false, false
		}
		return m.Package == appPackage, true
	}
	if bytes.Contains(manifest, []byte(appPackage)) {
		return true, true
	}
	u16 := make([]byte, 0, len(appPackage)*2)
	for _, r := range appPackage {
		u16 = append(u16, byte(r), 0)
	}
	if bytes.Contains(manifest, u16) {
		return true, true
	}
	// 二进制 AXML 且两种编码都没有包名 → 不是本 App。
	return false, true
}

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
	if err := validateAPK(data); err != nil {
		fail(w, http.StatusBadRequest, err.Error())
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
