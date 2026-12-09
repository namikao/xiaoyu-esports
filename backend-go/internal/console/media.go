package console

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"log"
	"mime/multipart"
	"net"
	"net/http"
	"path/filepath"
	"strconv"
	"strings"
	"time"
	"unicode"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

var imageTypes = map[string]string{"image/png": "png", "image/jpeg": "jpg", "image/webp": "webp"}

// slots 与 Python 版 SLOTS 一一对应，给素材列表标「正被哪个位置使用」。
var slots = []struct{ label string }{
	{"开机 Logo"},     // boot.logo_url
	{"默认背景（竖屏）"},    // bg.portrait_url
	{"默认背景（横屏/平板）"}, // bg.tablet_url
	{"聊天背景"},        // chat.bg_url
	{"转盘背景"},        // game.wheel_bg_url
	{"刮刮乐背景"},       // game.scratch_bg_url
	{"盲盒背景"},        // game.box_bg_url
}

type mediaItem struct {
	ID        int64    `json:"id"`
	URL       string   `json:"url"`
	Name      string   `json:"name"`
	Mime      string   `json:"mime"`
	Size      int64    `json:"size"`
	CreatedAt string   `json:"created_at"`
	UsedBy    []string `json:"used_by"`
}

const mediaCols = `id, skey, name, mime, size, created_at`

func (s *Server) objectURL(skey string) string { return s.cfg.PublicBase + "/" + skey }

func (s *Server) listMedia(w http.ResponseWriter, r *http.Request) {
	rows, err := s.db.Query(`SELECT ` + mediaCols + ` FROM media ORDER BY id DESC`)
	if err != nil {
		log.Printf("console: 读素材失败: %v", err)
		fail(w, http.StatusInternalServerError, "读取素材失败")
		return
	}
	items := []mediaItem{}
	for rows.Next() {
		var it mediaItem
		var skey string
		if err := rows.Scan(&it.ID, &skey, &it.Name, &it.Mime, &it.Size, &it.CreatedAt); err != nil {
			continue
		}
		it.URL = s.objectURL(skey)
		it.UsedBy = []string{}
		items = append(items, it)
	}
	rows.Close()

	used := s.usedLabels()
	for i := range items {
		if v, ok := used[items[i].URL]; ok {
			items[i].UsedBy = v
		}
	}
	writeJSON(w, http.StatusOK, map[string]any{"items": items})
}

// usedLabels 汇总外观里用到的图片地址 → 位置名。
func (s *Server) usedLabels() map[string][]string {
	used := map[string][]string{}
	rows, err := s.db.Query(`SELECT data FROM appearance`)
	if err != nil {
		return used
	}
	defer rows.Close()
	for rows.Next() {
		var raw string
		if rows.Scan(&raw) != nil {
			continue
		}
		var d Appearance
		if json.Unmarshal([]byte(raw), &d) != nil {
			continue
		}
		for i, u := range slotURLs(d) {
			if u != "" {
				used[u] = append(used[u], slots[i].label)
			}
		}
	}
	return used
}

func (s *Server) uploadMedia(w http.ResponseWriter, r *http.Request) {
	part, err := filePart(r)
	if err != nil {
		fail(w, http.StatusBadRequest, "上传内容解析失败")
		return
	}
	defer part.Close()

	mime := strings.ToLower(strings.TrimSpace(strings.Split(part.Header.Get("Content-Type"), ";")[0]))
	ext, ok := imageTypes[mime]
	if !ok {
		fail(w, http.StatusBadRequest, "只支持 PNG / JPG / WEBP")
		return
	}
	data, err := io.ReadAll(io.LimitReader(part, maxImage+1))
	if err != nil {
		fail(w, http.StatusBadRequest, "读取上传内容失败")
		return
	}
	if len(data) > maxImage {
		fail(w, http.StatusRequestEntityTooLarge, "图片太大了，8MB 以内")
		return
	}
	if len(data) == 0 {
		fail(w, http.StatusBadRequest, "空文件")
		return
	}
	if s.cfg.S3Key == "" || s.cfg.S3Secret == "" {
		fail(w, http.StatusInternalServerError, "对象存储没配置")
		return
	}

	sum := sha256.Sum256(data)
	sha := hex.EncodeToString(sum[:])[:12]
	skey := s.cfg.S3Prefix + "/" + sha + "." + ext
	if err := s.putObject(r.Context(), skey, mime, data); err != nil {
		fail(w, http.StatusBadGateway, "上传对象存储失败："+err.Error())
		return
	}

	name := safeName(part.FileName(), sha+"."+ext)
	if _, err := s.db.Exec(
		`INSERT INTO media(skey, name, mime, size, created_at) VALUES(?,?,?,?,?)
		 ON CONFLICT(skey) DO UPDATE SET name=excluded.name`,
		skey, name, mime, len(data), nowISO(),
	); err != nil {
		log.Printf("console: 保存素材失败: %v", err)
		fail(w, http.StatusInternalServerError, "保存素材记录失败")
		return
	}

	it := mediaItem{URL: s.objectURL(skey), UsedBy: []string{}}
	var k string
	if err := s.db.QueryRow(`SELECT `+mediaCols+` FROM media WHERE skey=?`, skey).
		Scan(&it.ID, &k, &it.Name, &it.Mime, &it.Size, &it.CreatedAt); err != nil {
		fail(w, http.StatusInternalServerError, "读取素材记录失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true, "item": it})
}

func (s *Server) deleteMedia(w http.ResponseWriter, r *http.Request) {
	id, err := strconv.ParseInt(r.PathValue("id"), 10, 64)
	if err != nil {
		fail(w, http.StatusNotFound, "图片不存在")
		return
	}
	var skey string
	if err := s.db.QueryRow(`SELECT skey FROM media WHERE id=?`, id).Scan(&skey); err != nil {
		fail(w, http.StatusNotFound, "图片不存在")
		return
	}
	url := s.objectURL(skey)

	// 外观里还在用的图不许删，先让运营换掉
	used := []string{}
	rows, err := s.db.Query(`SELECT data FROM appearance`)
	if err == nil {
		for rows.Next() {
			var raw string
			if rows.Scan(&raw) != nil {
				continue
			}
			var d Appearance
			if json.Unmarshal([]byte(raw), &d) != nil {
				continue
			}
			groups := []struct {
				name string
				urls []string
			}{
				{"boot", []string{d.Boot.LogoURL}},
				{"bg", []string{d.Bg.PortraitURL, d.Bg.TabletURL}},
				{"chat", []string{d.Chat.BgURL}},
				{"game", []string{d.Game.WheelBgURL, d.Game.ScratchBgURL, d.Game.BoxBgURL}},
			}
			for _, g := range groups {
				for _, u := range g.urls {
					if u != "" && u == url {
						used = append(used, g.name)
						break
					}
				}
			}
		}
		rows.Close()
	}
	if len(used) > 0 {
		fail(w, http.StatusConflict, "这张图正被外观设置使用，先在「外观」里换掉")
		return
	}

	s.deleteObject(r.Context(), skey) // 删对象失败也把记录删掉，避免列表卡住
	if _, err := s.db.Exec(`DELETE FROM media WHERE id=?`, id); err != nil {
		fail(w, http.StatusInternalServerError, "删除失败")
		return
	}
	writeJSON(w, http.StatusOK, map[string]any{"ok": true})
}

// filePart 取 multipart 里名为 file 的部分（Python 版 UploadFile 的字段名）。
func filePart(r *http.Request) (*multipart.Part, error) {
	mr, err := r.MultipartReader()
	if err != nil {
		return nil, err
	}
	for {
		p, err := mr.NextPart()
		if err != nil {
			return nil, err
		}
		if p.FormName() == "file" {
			return p, nil
		}
		p.Close()
	}
}

// safeName 对应 Python 的 re.sub(r"[^\w.\-\u4e00-\u9fff]+", "_", name)[:80]。
func safeName(filename, fallback string) string {
	var b strings.Builder
	dirty := false
	for _, c := range filepath.Base(filename) {
		if unicode.IsLetter(c) || unicode.IsDigit(c) || c == '_' || c == '.' || c == '-' {
			b.WriteRune(c)
			dirty = false
		} else if !dirty {
			b.WriteRune('_')
			dirty = true
		}
	}
	out := b.String()
	if rs := []rune(out); len(rs) > 80 {
		out = string(rs[:80])
	}
	if out == "" {
		return fallback
	}
	return out
}

func (s *Server) s3Client() (*s3.Client, error) {
	if s.cfg.S3Key == "" || s.cfg.S3Secret == "" {
		return nil, errors.New("对象存储没配置")
	}
	s.s3Mu.Lock()
	defer s.s3Mu.Unlock()
	if s.s3c == nil {
		s.s3c = s3.New(s3.Options{
			Region:       s.cfg.S3Region,
			BaseEndpoint: aws.String(s.cfg.S3Endpoint), // 虚拟主机风格，同 boto3 addressing_style=virtual
			Credentials:  credentials.NewStaticCredentialsProvider(s.cfg.S3Key, s.cfg.S3Secret, ""),
			HTTPClient: &http.Client{Transport: &http.Transport{
				Proxy:                 http.ProxyFromEnvironment,
				DialContext:           (&net.Dialer{Timeout: 8 * time.Second}).DialContext,
				ResponseHeaderTimeout: 60 * time.Second, // 上传大文件不设总超时，同 Python read_timeout
			}},
		})
	}
	return s.s3c, nil
}

func (s *Server) putObject(ctx context.Context, key, contentType string, data []byte) error {
	c, err := s.s3Client()
	if err != nil {
		return err
	}
	_, err = c.PutObject(ctx, &s3.PutObjectInput{
		Bucket:       aws.String(s.cfg.S3Bucket),
		Key:          aws.String(key),
		Body:         bytes.NewReader(data),
		ContentType:  aws.String(contentType),
		CacheControl: aws.String("public, max-age=31536000, immutable"),
	})
	return err
}

func (s *Server) deleteObject(ctx context.Context, key string) {
	c, err := s.s3Client()
	if err != nil {
		return
	}
	if _, err := c.DeleteObject(ctx, &s3.DeleteObjectInput{
		Bucket: aws.String(s.cfg.S3Bucket),
		Key:    aws.String(key),
	}); err != nil {
		log.Printf("console: 删对象存储失败（已忽略）: %v", err)
	}
}
