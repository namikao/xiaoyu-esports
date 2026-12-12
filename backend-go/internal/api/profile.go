package api

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"io"
	"mime/multipart"
	"net/http"
	"os"
	"strings"
	"time"
	"unicode"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

// 个人资料自助修改：昵称 + 头像。两个开关和头像候选列表都在 app_config 里，
// App 从 /api/v1/config 读，后台在控制台改。缺省一律「允许」，与老版本行为一致。
const (
	profileNickEditKey   = "profile_nick_edit"
	profileAvatarEditKey = "profile_avatar_edit"
	avatarPresetsKey     = "avatar_presets"
	avatarMaxBytes       = 3 << 20
)

func (s *Server) registerProfile(m *http.ServeMux) {
	s.initProfile()
	m.HandleFunc("POST /api/v1/profile/nickname", s.profileNickname)
	m.HandleFunc("POST /api/v1/profile/avatar", s.profileAvatar)
}

// initProfile 给老库补 users.avatar，并写入三个配置键的默认值（只 INSERT OR IGNORE）。
func (s *Server) initProfile() {
	s.lotteryEnsureColumn("users", "avatar",
		"ALTER TABLE users ADD COLUMN avatar TEXT NOT NULL DEFAULT ''")
	t := nowISO()
	for _, kv := range [][2]string{
		{profileNickEditKey, "1"},
		{profileAvatarEditKey, "1"},
		{avatarPresetsKey, ""},
	} {
		if _, err := s.Store.DB.Exec(
			`INSERT OR IGNORE INTO app_config(k, v, updated_at) VALUES (?,?,?)`, kv[0], kv[1], t,
		); err != nil {
			logProfilef("seed %s: %v", kv[0], err)
		}
	}
}

func logProfilef(format string, args ...any) {
	// 启动期出错只记录，不要因为资料模块把整个服务打挂
	fmt.Fprintf(os.Stderr, "[profile] "+format+"\n", args...)
}

// configOn 缺键或空值都算开启，只有明确写 0/false/off/no 才关。
func (s *Server) configOn(key string) bool {
	var v string
	if err := s.Store.DB.QueryRow(`SELECT v FROM app_config WHERE k=?`, key).Scan(&v); err != nil {
		return true
	}
	switch strings.ToLower(strings.TrimSpace(v)) {
	case "0", "false", "off", "no":
		return false
	}
	return true
}

// avatarPresetList 后台配置的候选头像，一行一个（也接受逗号分隔）。
func (s *Server) avatarPresetList() []string {
	var raw string
	_ = s.Store.DB.QueryRow(`SELECT v FROM app_config WHERE k=?`, avatarPresetsKey).Scan(&raw)
	out := make([]string, 0, 8)
	for _, line := range strings.FieldsFunc(raw, func(r rune) bool {
		return r == '\n' || r == '\r' || r == ',' || r == ' '
	}) {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "http://") || strings.HasPrefix(line, "https://") {
			out = append(out, line)
		}
	}
	return out
}

func (s *Server) profileNickname(w http.ResponseWriter, r *http.Request) {
	u, ok := s.userFromRequest(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	if !s.configOn(profileNickEditKey) {
		fail(w, http.StatusForbidden, "后台已关闭自助改昵称")
		return
	}
	var in struct {
		Nick string `json:"nick"`
	}
	if err := readJSON(r, &in); err != nil {
		fail(w, http.StatusUnprocessableEntity, "请求格式不对")
		return
	}
	nick := strings.TrimSpace(in.Nick)
	n := len([]rune(nick))
	if n < 2 || n > 16 {
		fail(w, http.StatusBadRequest, "昵称要 2–16 个字")
		return
	}
	for _, c := range nick {
		if unicode.IsControl(c) {
			fail(w, http.StatusBadRequest, "昵称里有非法字符")
			return
		}
	}
	if _, err := s.Store.DB.Exec(`UPDATE users SET nick=? WHERE id=?`, nick, u.ID); err != nil {
		fail(w, http.StatusInternalServerError, "保存昵称失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "user": toPublicUser(u.ID, u.Email, nick, u.Avatar)})
}

// profileAvatar 两种用法：
//  1. multipart/form-data，字段 file：上传图片到对象存储 xiaoyu/avatar/；
//  2. JSON {"url": "..."}：从后台配置的候选头像里挑一个。
func (s *Server) profileAvatar(w http.ResponseWriter, r *http.Request) {
	u, ok := s.userFromRequest(r)
	if !ok {
		fail(w, http.StatusUnauthorized, "请先登录")
		return
	}
	if !s.configOn(profileAvatarEditKey) {
		fail(w, http.StatusForbidden, "后台已关闭自助改头像")
		return
	}

	var avatar string
	if strings.HasPrefix(strings.ToLower(r.Header.Get("Content-Type")), "multipart/form-data") {
		part, err := avatarPart(r)
		if err != nil {
			fail(w, http.StatusBadRequest, "上传内容解析失败")
			return
		}
		defer part.Close()
		data, err := io.ReadAll(io.LimitReader(part, avatarMaxBytes+1))
		if err != nil {
			fail(w, http.StatusBadRequest, "读取上传内容失败")
			return
		}
		if len(data) > avatarMaxBytes {
			fail(w, http.StatusRequestEntityTooLarge, "头像太大了，3MB 以内")
			return
		}
		mime, ext, ok := imageMagic(data)
		if !ok {
			fail(w, http.StatusBadRequest, "只支持 jpg / png / webp")
			return
		}
		cfg := svcArchiveConfig()
		cli := svcS3Client(cfg)
		if cli == nil {
			fail(w, http.StatusInternalServerError, "对象存储没配置")
			return
		}
		sum := sha256.Sum256(data)
		key := fmt.Sprintf("xiaoyu/avatar/%s.%s", hex.EncodeToString(sum[:])[:12], ext)
		ctx, cancel := context.WithTimeout(r.Context(), 30*time.Second)
		defer cancel()
		if _, err := cli.PutObject(ctx, &s3.PutObjectInput{
			Bucket:       aws.String(cfg.bucket),
			Key:          aws.String(key),
			Body:         bytes.NewReader(data),
			ContentType:  aws.String(mime),
			CacheControl: aws.String("public, max-age=31536000, immutable"),
		}); err != nil {
			fail(w, http.StatusBadGateway, "上传对象存储失败："+err.Error())
			return
		}
		avatar = cfg.publicBase + "/" + key
	} else {
		var in struct {
			URL string `json:"url"`
		}
		if err := readJSON(r, &in); err != nil {
			fail(w, http.StatusUnprocessableEntity, "请求格式不对")
			return
		}
		url := strings.TrimSpace(in.URL)
		presets := s.avatarPresetList()
		allowed := false
		for _, p := range presets {
			if p == url {
				allowed = true
				break
			}
		}
		if !allowed {
			fail(w, http.StatusBadRequest, "这个头像不在可选列表里")
			return
		}
		avatar = url
	}

	if _, err := s.Store.DB.Exec(`UPDATE users SET avatar=? WHERE id=?`, avatar, u.ID); err != nil {
		fail(w, http.StatusInternalServerError, "保存头像失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{
		"ok": true, "user": toPublicUser(u.ID, u.Email, u.Nick, avatar),
	})
}

// imageMagic 只按文件头认格式，不信任扩展名。
func imageMagic(data []byte) (mime, ext string, ok bool) {
	switch {
	case len(data) >= 3 && data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF:
		return "image/jpeg", "jpg", true
	case len(data) >= 8 && bytes.Equal(data[:8], []byte{0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}):
		return "image/png", "png", true
	case len(data) >= 12 && bytes.Equal(data[:4], []byte("RIFF")) && bytes.Equal(data[8:12], []byte("WEBP")):
		return "image/webp", "webp", true
	}
	return "", "", false
}

// avatarPart 取 multipart 里的图片字段（file 或 image）。
func avatarPart(r *http.Request) (*multipart.Part, error) {
	mr, err := r.MultipartReader()
	if err != nil {
		return nil, err
	}
	for {
		p, err := mr.NextPart()
		if err != nil {
			return nil, err
		}
		if n := p.FormName(); n == "file" || n == "image" {
			return p, nil
		}
		_ = p.Close()
	}
}
