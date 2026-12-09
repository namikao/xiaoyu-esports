package api

import "net/http"

func (s *Server) health(w http.ResponseWriter, r *http.Request) {
	writeJSON(w, http.StatusOK, map[string]any{
		"ok":      true,
		"service": "xiaoyu-esports-backend",
		"time":    nowISO(),
	})
}
