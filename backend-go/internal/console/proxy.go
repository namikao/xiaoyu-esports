package console

import (
	"io"
	"net/http"
	"strings"
)

// 只透传这些请求头（与 Python 版 PROXY_HEADERS 一致）。
var proxyReqHeaders = []string{"Content-Type", "Content-Disposition", "Cookie", "Authorization", "Accept"}

var proxyRespHeaders = map[string]bool{
	"content-type":        true,
	"set-cookie":          true,
	"content-disposition": true,
	"cache-control":       true,
	"etag":                true,
}

// proxyAdmin 把其余 /api/admin/* 原样转给 8080，并带上 X-Service-Key。
// 请求体边读边转（不整份读进内存），80MB 的注入 SO 才能过；长度限制交给 8080。
func (s *Server) proxyAdmin(w http.ResponseWriter, r *http.Request) {
	target := s.cfg.Upstream + "/api/admin/" + r.PathValue("path")
	if r.URL.RawQuery != "" {
		target += "?" + r.URL.RawQuery
	}
	req, err := http.NewRequestWithContext(r.Context(), r.Method, target, r.Body)
	if err != nil {
		fail(w, http.StatusInternalServerError, "构造请求失败")
		return
	}
	req.ContentLength = r.ContentLength
	for _, h := range proxyReqHeaders {
		for _, v := range r.Header.Values(h) {
			req.Header.Add(h, v)
		}
	}
	if s.cfg.ServiceKey != "" {
		req.Header.Set("X-Service-Key", s.cfg.ServiceKey)
	}

	resp, err := s.proxy.Do(req)
	if err != nil {
		fail(w, http.StatusServiceUnavailable, "主服务暂时连不上，稍后再试")
		return
	}
	defer resp.Body.Close()

	for k, vv := range resp.Header {
		if proxyRespHeaders[strings.ToLower(k)] {
			for _, v := range vv {
				w.Header().Add(k, v)
			}
		}
	}
	w.WriteHeader(resp.StatusCode)
	_, _ = io.Copy(w, resp.Body)
}
