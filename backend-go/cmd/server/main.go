package main

import (
	"log"
	"net/http"
	"os"
	"path/filepath"
	"time"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/api"
	"github.com/namikao/xiaoyu-esports/backend-go/internal/db"
)

func envOr(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

func main() {
	// 与 Python 版一致：ADMIN_PASSWORD 必须由环境变量提供，没有默认值。
	if os.Getenv("ADMIN_PASSWORD") == "" {
		log.Fatal("ADMIN_PASSWORD 未设置：后台登录密码必须通过环境变量提供")
	}
	port := envOr("PORT", "8080")
	dbPath := envOr("DB_PATH", filepath.Join("data", "211.db"))

	st, err := db.Open(dbPath)
	if err != nil {
		log.Fatalf("打开数据库失败: %v", err)
	}
	defer st.DB.Close()

	s := api.New(st)
	for _, dir := range []string{s.SoDir, s.ApkDir, s.InjectDir} {
		if err := os.MkdirAll(dir, 0o755); err != nil {
			log.Fatalf("创建目录 %s 失败: %v", dir, err)
		}
	}

	srv := &http.Server{
		Addr:              ":" + port,
		Handler:           s.Routes(),
		ReadHeaderTimeout: 10 * time.Second,
	}
	log.Printf("xiaoyu-backend listening on :%s (db=%s)", port, dbPath)
	log.Fatal(srv.ListenAndServe())
}
