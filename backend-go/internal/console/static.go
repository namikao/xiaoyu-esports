package console

import (
	"net/http"
	"os"
	"path/filepath"
	"strings"
)

// spa 托管 Vue 构建产物：静态文件优先，找不到就回 index.html（前端路由）。
func (s *Server) spa(w http.ResponseWriter, r *http.Request) {
	full := r.PathValue("path")
	if strings.HasPrefix(full, "api/") || strings.HasPrefix(full, "media/") {
		fail(w, http.StatusNotFound, "Not Found")
		return
	}

	root := filepath.Clean(s.cfg.StaticDir)
	if full != "" {
		p := filepath.Join(root, filepath.FromSlash(full))
		// Join 会 Clean，仍要挡住 ../ 逃出静态目录
		if strings.HasPrefix(p, root+string(os.PathSeparator)) {
			if fi, err := os.Stat(p); err == nil && fi.Mode().IsRegular() {
				http.ServeFile(w, r, p)
				return
			}
		}
	}

	index := filepath.Join(root, "index.html")
	if fi, err := os.Stat(index); err != nil || !fi.Mode().IsRegular() {
		fail(w, http.StatusServiceUnavailable, "前端还没构建，先放构建产物到 static/")
		return
	}
	http.ServeFile(w, r, index)
}
