// Package lanzou 匿名解析蓝奏云分享目录，并把文件 key 换成可直下的地址。
// 只读公开页面，不需要账号；LANZOU_USER / LANZOU_PASS 仅从环境变量读取，
// 不写进代码、注释、日志（当前流程用不到登录）。
//
// 流程（2026-12 实测）：
//  1. GET 分享页 → filemoreajax 需要的 fid/uid/puid/t/k
//  2. POST /filemoreajax.php?file=<fid> 分页取文件列表
//  3. GET /<key> → /tp/<key>?webtp=... → hyggid
//  4. GET <节点>/file/?<hyggid> → 验证页的 file/sign
//  5. POST <节点>/file/ajax.php {file,el=2,sign} → {zt:1,url:<直链>}
package lanzou

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"regexp"
	"strconv"
	"strings"
	"time"
)

// DefaultShare 球球大作战全版本分享目录。
const DefaultShare = "https://aevum.lanzoub.com/b00oeee4pc"

// DefaultPoxiao 破晓直装分享目录（另一个站点域名，页面结构与球球一致）。
const DefaultPoxiao = "https://wwaqj.lanzouw.com/b0fqmxtpg"

const ua = "Mozilla/5.0 (Linux; Android 13; PHK110) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

// File 是分享目录里的一个文件。
type File struct {
	Key  string
	Name string
	Size int64
}

// Client 一个分享对应一个实例。
type Client struct {
	Share string
	HTTP  *http.Client
	User  string // LANZOU_USER，匿名流程用不到
	Pass  string // LANZOU_PASS，同上
}

// NewFromEnv 按 app 返回蓝奏客户端：bob（球球大作战）/ poxiao（破晓直装）。
// LANZOU_SHARE 是旧变量，仍作为 bob 的次选，兼容线上已有配置。
func NewFromEnv() map[string]*Client {
	bob := envOr("LANZOU_SHARE_BOB", envOr("LANZOU_SHARE", DefaultShare))
	return map[string]*Client{
		"bob":    {Share: bob, User: os.Getenv("LANZOU_USER"), Pass: os.Getenv("LANZOU_PASS")},
		"poxiao": {Share: envOr("LANZOU_SHARE_POXIAO", DefaultPoxiao), User: os.Getenv("LANZOU_USER"), Pass: os.Getenv("LANZOU_PASS")},
	}
}

func envOr(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

func (c *Client) client() *http.Client {
	if c.HTTP != nil {
		return c.HTTP
	}
	return &http.Client{Timeout: 25 * time.Second}
}

func (c *Client) share() string {
	if c.Share != "" {
		return c.Share
	}
	return DefaultShare
}

// 蓝奏以前把这些值写成固定变量名，留作兜底。
const (
	fallbackT = "iay01h"
	fallbackK = "_gwc3a"
)

var (
	reFid  = regexp.MustCompile(`filemoreajax\.php\?file=(\d+)`)
	reUid  = regexp.MustCompile(`'uid':\s*'(\d+)'`)
	rePuid = regexp.MustCompile(`'puid':\s*'([^']+)'`)
	// 变量名每次随机生成，data 里用名字引用：'t':ib4fit, 'k':_h2rkm
	reTName = regexp.MustCompile(`'t'\s*:\s*'?([A-Za-z_]\w*)`)
	reKName = regexp.MustCompile(`'k'\s*:\s*'?([A-Za-z_]\w*)`)
	// 页面里所有 var x = '...' 声明，按名查值
	reVarDecl = regexp.MustCompile(`var\s+([A-Za-z_]\w*)\s*=\s*'([^']*)'`)

	reTPHref  = regexp.MustCompile(`/tp/[^'"\s]+`)
	reHyggid  = regexp.MustCompile(`var hyggid = '([^']+)'`)
	reVkjxld  = regexp.MustCompile(`var vkjxld = '([^']+)'`)
	reFileArg = regexp.MustCompile(`'file':'([^']+)'`)
	reSignArg = regexp.MustCompile(`'sign':'([^']+)'`)
	reNodeURL = regexp.MustCompile(`window\.location\.href="(https?://[^"]+)"`)
	reDingURL = regexp.MustCompile(`href="(https?://[^"]+)"\s+id="ding"`)
	reSizeNum = regexp.MustCompile(`([\d.]+)\s*([KMGT])`)
)

type shareParams struct {
	Fid, Uid, Puid, T, K string
}

func parseShareParams(html string) shareParams {
	decls := map[string]string{}
	for _, m := range reVarDecl.FindAllStringSubmatch(html, -1) {
		if _, ok := decls[m[1]]; !ok {
			decls[m[1]] = m[2]
		}
	}

	var p shareParams
	if m := reFid.FindStringSubmatch(html); m != nil {
		p.Fid = m[1]
	}
	if m := reUid.FindStringSubmatch(html); m != nil {
		p.Uid = m[1]
	}
	if m := rePuid.FindStringSubmatch(html); m != nil {
		p.Puid = m[1]
	}
	p.T = varByName(html, reTName, decls, fallbackT)
	p.K = varByName(html, reKName, decls, fallbackK)
	return p
}

// varByName 先用 data 里引用的变量名取值，取不到再退回旧版写死的名字。
func varByName(html string, nameRe *regexp.Regexp, decls map[string]string, fallback string) string {
	if m := nameRe.FindStringSubmatch(html); m != nil {
		if v := decls[m[1]]; v != "" {
			return v
		}
	}
	return decls[fallback]
}

// missing 列出缺的参数名，好让报错说清是哪个没解析出来。
func (p shareParams) missing() string {
	var miss []string
	add := func(name, v string) {
		if v == "" {
			miss = append(miss, name)
		}
	}
	add("fid", p.Fid)
	add("uid", p.Uid)
	add("puid", p.Puid)
	add("t", p.T)
	add("k", p.K)
	return strings.Join(miss, "/")
}

// ParseSize 把蓝奏的 "167.8 M" 换成字节数；认不出来返回 0。
func ParseSize(s string) int64 {
	m := reSizeNum.FindStringSubmatch(strings.ToUpper(s))
	if m == nil {
		return 0
	}
	f, err := strconv.ParseFloat(m[1], 64)
	if err != nil {
		return 0
	}
	mult := map[string]float64{"K": 1 << 10, "M": 1 << 20, "G": 1 << 30, "T": 1 << 40}[m[2]]
	return int64(f * mult)
}

func (c *Client) get(rawURL, referer string) (string, error) {
	req, err := http.NewRequest(http.MethodGet, rawURL, nil)
	if err != nil {
		return "", err
	}
	req.Header.Set("User-Agent", ua)
	if referer != "" {
		req.Header.Set("Referer", referer)
	}
	resp, err := c.client().Do(req)
	if err != nil {
		return "", fmt.Errorf("连不上蓝奏（%s）", hostOf(rawURL))
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if err != nil {
		return "", errors.New("读取蓝奏页面失败")
	}
	if resp.StatusCode != http.StatusOK {
		return "", fmt.Errorf("蓝奏返回 HTTP %d", resp.StatusCode)
	}
	return string(body), nil
}

func hostOf(rawURL string) string {
	if u, err := url.Parse(rawURL); err == nil {
		return u.Host
	}
	return rawURL
}

// List 取分享目录里的全部文件。
func (c *Client) List() ([]File, error) {
	share := c.share()
	u, err := url.Parse(share)
	if err != nil || u.Host == "" {
		return nil, errors.New("分享地址不对")
	}
	html, err := c.get(share, "")
	if err != nil {
		return nil, err
	}
	p := parseShareParams(html)
	if miss := p.missing(); miss != "" {
		return nil, fmt.Errorf("分享页解析失败：缺少参数 %s（分享可能失效或需要密码）", miss)
	}
	endpoint := u.Scheme + "://" + u.Host + "/filemoreajax.php?file=" + p.Fid

	out := []File{}
	for pg := 1; pg <= 40; pg++ {
		items, err := c.filePage(endpoint, share, p, pg)
		if err != nil {
			return nil, err
		}
		if len(items) == 0 {
			break
		}
		out = append(out, items...)
		if len(items) < 50 { // 每页 50 条，不满就是最后一页
			break
		}
	}
	if len(out) == 0 {
		return nil, errors.New("分享里没有文件")
	}
	return out, nil
}

func (c *Client) filePage(endpoint, referer string, p shareParams, pg int) ([]File, error) {
	form := url.Values{
		"lx": {"2"}, "fid": {p.Fid}, "uid": {p.Uid}, "puid": {p.Puid},
		"pg": {strconv.Itoa(pg)}, "rep": {"0"}, "t": {p.T}, "k": {p.K},
		"up": {"1"}, "vip": {"0"}, "webfoldersign": {""},
	}
	req, err := http.NewRequest(http.MethodPost, endpoint, strings.NewReader(form.Encode()))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
	req.Header.Set("User-Agent", ua)
	req.Header.Set("Referer", referer)
	req.Header.Set("X-Requested-With", "XMLHttpRequest")

	resp, err := c.client().Do(req)
	if err != nil {
		return nil, fmt.Errorf("连不上蓝奏（%s）", hostOf(endpoint))
	}
	defer resp.Body.Close()
	var raw struct {
		Zt   json.RawMessage `json:"zt"`
		Info string          `json:"info"`
		Text []struct {
			ID   string `json:"id"`
			Name string `json:"name_all"`
			Size string `json:"size"`
			T    int    `json:"t"`
		} `json:"text"`
	}
	if err := json.NewDecoder(io.LimitReader(resp.Body, 4<<20)).Decode(&raw); err != nil {
		return nil, fmt.Errorf("蓝奏文件列表返回异常（HTTP %d）", resp.StatusCode)
	}
	if strings.Trim(string(raw.Zt), `"`) != "1" {
		if raw.Info != "" && raw.Info != "sucess" {
			return nil, fmt.Errorf("蓝奏文件列表失败：%s", raw.Info)
		}
		return nil, errors.New("蓝奏文件列表失败：返回码不是 1")
	}

	out := make([]File, 0, len(raw.Text))
	for _, it := range raw.Text {
		// t==1 是推广位（id 是外链），id==-1 是占位，都不要
		if it.ID == "" || it.ID == "-1" || it.T == 1 {
			continue
		}
		out = append(out, File{Key: it.ID, Name: it.Name, Size: ParseSize(it.Size)})
	}
	return out, nil
}

// Direct 把文件 key 换成蓝奏的直链（不落盘、不下载，只换地址）。
func (c *Client) Direct(key string) (string, error) {
	key = strings.TrimSpace(key)
	if key == "" {
		return "", errors.New("缺少文件 key")
	}
	u, err := url.Parse(c.share())
	if err != nil || u.Host == "" {
		return "", errors.New("分享地址不对")
	}
	origin := u.Scheme + "://" + u.Host
	fileURL := origin + "/" + url.PathEscape(key)

	page, err := c.get(fileURL, "")
	if err != nil {
		return "", err
	}
	href := reTPHref.FindString(page)
	if href == "" {
		return "", errors.New("蓝奏文件页解析失败：没找到下载入口（分享可能已失效）")
	}
	tpURL := href
	if !strings.HasPrefix(tpURL, "http") {
		tpURL = origin + tpURL
	}
	tpPage, err := c.get(tpURL, fileURL)
	if err != nil {
		return "", err
	}
	hyg := reHyggid.FindStringSubmatch(tpPage)
	if hyg == nil {
		return "", errors.New("蓝奏下载页解析失败：没找到 hyggid")
	}

	// vkjxld 有两处声明：默认域名和 kdns2 加载失败时的备用域名。
	// 浏览器里 kdns2 常常加载不出来，所以从后往前试；报错保留第一个（首选域名）的，
	// 免得被备用域名连不上的错误盖住真正原因。
	bases := reVkjxld.FindAllStringSubmatch(tpPage, -1)
	var firstErr error
	for i := len(bases) - 1; i >= 0; i-- {
		link, err := c.exchange(bases[i][1]+hyg[1], tpURL)
		if err == nil {
			return link, nil
		}
		if firstErr == nil {
			firstErr = err
		}
	}
	if firstErr == nil {
		firstErr = errors.New("蓝奏下载页解析失败：没找到节点地址")
	}
	return "", firstErr
}

// exchange 走节点页换直链。节点页有两种形态：
//  1. 正常：有「验证」表单（file/sign），POST ajax.php 换；
//  2. 本机已被节点放行：页面里直接写了 window.location.href="<直链>"。
func (c *Client) exchange(nodeURL, referer string) (string, error) {
	html, err := c.get(nodeURL, referer)
	if err != nil {
		return "", err
	}
	if m := reNodeURL.FindStringSubmatch(html); m != nil {
		return m[1], nil
	}
	if m := reDingURL.FindStringSubmatch(html); m != nil {
		return m[1], nil
	}
	f := reFileArg.FindStringSubmatch(html)
	s := reSignArg.FindStringSubmatch(html)
	if f == nil || s == nil {
		return "", errors.New("蓝奏下载页解析失败：既没有直链也没有验证参数")
	}

	nu, err := url.Parse(nodeURL)
	if err != nil {
		return "", errors.New("蓝奏节点地址不对")
	}
	ajaxURL := nu.Scheme + "://" + nu.Host + strings.TrimSuffix(nu.Path, "/") + "/ajax.php"

	form := url.Values{"file": {f[1]}, "el": {"2"}, "sign": {s[1]}}
	req, err := http.NewRequest(http.MethodPost, ajaxURL, strings.NewReader(form.Encode()))
	if err != nil {
		return "", err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
	req.Header.Set("User-Agent", ua)
	req.Header.Set("Referer", nodeURL)
	req.Header.Set("X-Requested-With", "XMLHttpRequest")

	resp, err := c.client().Do(req)
	if err != nil {
		return "", fmt.Errorf("连不上蓝奏节点（%s）", nu.Host)
	}
	defer resp.Body.Close()
	var out struct {
		Zt  json.RawMessage `json:"zt"`
		URL string          `json:"url"`
	}
	if err := json.NewDecoder(io.LimitReader(resp.Body, 8<<10)).Decode(&out); err != nil {
		return "", fmt.Errorf("蓝奏换链返回异常（HTTP %d）", resp.StatusCode)
	}
	if !strings.HasPrefix(out.URL, "http") {
		msg := strings.TrimSpace(out.URL)
		if msg == "" {
			msg = "没有返回直链"
		}
		return "", fmt.Errorf("蓝奏换链失败：%s", msg)
	}
	return out.URL, nil
}
