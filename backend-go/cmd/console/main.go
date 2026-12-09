// 小雨电竞运营控制台（8081），Python 版 console/backend/app.py 的 Go 移植。
package main

import (
	"log"
	"net/http"
	"os"

	"github.com/namikao/xiaoyu-esports/backend-go/internal/console"
)

func main() {
	srv, err := console.New(console.ConfigFromEnv())
	if err != nil {
		log.Fatalf("console: 初始化失败: %v", err)
	}
	addr := os.Getenv("CONSOLE_ADDR")
	if addr == "" {
		addr = ":8081"
	}
	log.Printf("xiaoyu console 监听 %s", addr)
	if err := http.ListenAndServe(addr, srv.Routes()); err != nil {
		log.Fatalf("console: %v", err)
	}
}
