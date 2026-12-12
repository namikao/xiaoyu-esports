package console

import (
	"archive/zip"
	"bytes"
	"strings"
	"testing"
)

// zipWithManifest 造一个最小 APK：只放一个 AndroidManifest.xml（内容随便）。
func zipWithManifest(t *testing.T, manifest []byte, extra map[string]string) []byte {
	t.Helper()
	var buf bytes.Buffer
	zw := zip.NewWriter(&buf)
	if manifest != nil {
		w, err := zw.Create("AndroidManifest.xml")
		if err != nil {
			t.Fatalf("zip create: %v", err)
		}
		if _, err := w.Write(manifest); err != nil {
			t.Fatalf("zip write: %v", err)
		}
	}
	for name, body := range extra {
		w, err := zw.Create(name)
		if err != nil {
			t.Fatalf("zip create %s: %v", name, err)
		}
		if _, err := w.Write([]byte(body)); err != nil {
			t.Fatalf("zip write %s: %v", name, err)
		}
	}
	if err := zw.Close(); err != nil {
		t.Fatalf("zip close: %v", err)
	}
	return buf.Bytes()
}

func utf16le(s string) []byte {
	out := make([]byte, 0, len(s)*2)
	for _, r := range s {
		out = append(out, byte(r), 0)
	}
	return out
}

// 真事：2026-12-10 有人把 Go 服务器二进制改名 .apk 传上来，公读在桶里待了一整天。
func TestValidateAPKRejectsELF(t *testing.T) {
	data := append([]byte{0x7f, 'E', 'L', 'F', 2, 1, 1, 0}, bytes.Repeat([]byte{0}, 20_000)...)
	err := validateAPK(data)
	if err == nil {
		t.Fatal("ELF 伪装成 .apk 必须被拒")
	}
	if !strings.Contains(err.Error(), "ZIP") {
		t.Fatalf("错误信息应说明不是 ZIP，实际: %v", err)
	}
}

func TestValidateAPKRejectsPE(t *testing.T) {
	data := append([]byte("MZ\x90\x00"), bytes.Repeat([]byte{0}, 20_000)...)
	if err := validateAPK(data); err == nil {
		t.Fatal("Windows PE 伪装成 .apk 必须被拒")
	}
}

func TestValidateAPKRequiresManifest(t *testing.T) {
	data := zipWithManifest(t, nil, map[string]string{"classes.dex": "dex\n035"})
	err := validateAPK(data)
	if err == nil || !strings.Contains(err.Error(), "AndroidManifest.xml") {
		t.Fatalf("缺 AndroidManifest.xml 应被拒，实际: %v", err)
	}
}

// AGP 目前把包名写在 UTF-16LE 的字符串池里。
func TestValidateAPKAcceptsUTF16Manifest(t *testing.T) {
	manifest := append([]byte{0x03, 0x00, 0x08, 0x00}, utf16le("com.xiaoyu.dj")...)
	if err := validateAPK(zipWithManifest(t, manifest, nil)); err != nil {
		t.Fatalf("正常 APK 不该被拒: %v", err)
	}
}

func TestValidateAPKAcceptsUTF8Manifest(t *testing.T) {
	manifest := []byte("\x03\x00\x08\x00com.xiaoyu.dj")
	if err := validateAPK(zipWithManifest(t, manifest, nil)); err != nil {
		t.Fatalf("UTF-8 字符串池的 APK 不该被拒: %v", err)
	}
}

func TestValidateAPKAcceptsTextManifest(t *testing.T) {
	manifest := []byte(`<?xml version="1.0"?><manifest package="com.xiaoyu.dj"/>`)
	if err := validateAPK(zipWithManifest(t, manifest, nil)); err != nil {
		t.Fatalf("文本清单不该被拒: %v", err)
	}
}

func TestValidateAPKRejectsOtherPackage(t *testing.T) {
	manifest := append([]byte{0x03, 0x00, 0x08, 0x00}, utf16le("com.other.app")...)
	err := validateAPK(zipWithManifest(t, manifest, nil))
	if err == nil || !strings.Contains(err.Error(), "package") {
		t.Fatalf("别的 App 的包应被拒，实际: %v", err)
	}
}
