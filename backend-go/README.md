# 小雨电竞后端（Go 版）

`backend/app.py`（FastAPI）的 Go 重写，目标是**同一个 `211.db`、同一套接口字段**，可以和 Python 版并行/切换运行。

只用标准库：`net/http`（Go 1.22 路由 pattern）+ `database/sql` + `modernc.org/sqlite`（纯 Go，无需 CGO）。

## 编译

```bash
cd backend-go
go build -o xiaoyu-backend ./cmd/server

# 与 CI 相同的静态交叉编译
CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -o xiaoyu-backend ./cmd/server
```

国内网络可加 `GOPROXY=https://goproxy.cn`。

## 运行

```bash
export ADMIN_PASSWORD='...'           # 必填，无默认值（与 Python 版一致）
export DB_PATH=./data/211.db          # 默认 ./data/211.db
export PORT=8080                      # 默认 8080
export SERVICE_KEY='...'              # 可选，控制台反代用的共享密钥
./xiaoyu-backend
```

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `ADMIN_PASSWORD` | 无（必填） | 后台登录密码，缺失时进程拒绝启动 |
| `DB_PATH` | `./data/211.db` | SQLite 文件，与 Python 版共用 |
| `PORT` | `8080` | 监听端口 |
| `SERVICE_KEY` | 空 | 请求头 `X-Service-Key` 命中即视为管理员（控制台反代） |
| `SO_DIR` | `./data/so` | 模块 `.so` 存放目录 |
| `APK_DIR` | `./data/apk` | 模块 `.apk` 存放目录 |
| `SMTP_USER` / `SMTP_PASS` | 空 | 发件邮箱与授权码；优先级高于后台面板里存的 |
| `SMTP_HOST` / `SMTP_PORT` | `smtp.qq.com` / `465` | QQ 邮箱 SMTP over SSL |

## 已实现的接口

公开：

- `GET /api/v1/health`
- `GET /api/v1/config`
- `GET /api/v1/announcements?limit=20`
- `GET /api/v1/announcement/latest`
- `POST /api/v1/feedback`
- `GET /api/v1/start/modules`
- `GET /api/v1/start/modules/{id}/so`
- `GET /api/v1/start/modules/{id}/apk`

管理（`sid` cookie 或 `X-Service-Key`）：

- `POST /api/admin/login`、`POST /api/admin/logout`、`GET /api/admin/me`
- `GET /api/admin/stats`
- `GET|POST /api/admin/announcements`、`PUT|DELETE /api/admin/announcements/{id}`
- `GET|PUT /api/admin/config`
- `GET /api/admin/feedback`、`PATCH|PUT /api/admin/feedback/{id}`
- `GET|POST /api/admin/start/modules`、`PUT|DELETE /api/admin/start/modules/{id}`
- `POST /api/admin/start/modules/{id}/so`、`POST /api/admin/start/modules/{id}/apk`（multipart 字段名 `file`）
- `GET|POST /api/admin/smtp`、`POST /api/admin/smtp/test`

## 和 Python 版的关系

- 表结构（`SCHEMA` + `SOCIAL_SCHEMA` + `start_modules` 的 `so_name/so_stored/apk_stored` 追加列）与 `backend/app.py` 逐字一致，线上 `211.db` 直接可用；空库会自动写入同样的默认公告、默认配置与 `meta.secret`。
- 会话表、cookie 名（`sid`）、7 天有效期、`now_iso()` 格式（`2006-01-02 15:04:05`，东八区）都保持一致。
- 密码比较用恒定时间；密码只从环境变量读取，仓库不含任何密钥。

### 当前差异（整合阶段处理）

- `lottery` / `service` / `users` / `console` 四个模块由其他 agent 移植，`Routes()` 里预留了 `s.registerXxx(m)` 调用位置，本阶段**刻意不调用**，以免编译依赖未完成的代码。
- 上传 `.so` 后，Python 版会重建「含全部 SO」的共享 APK；Go 版目前只保存 SO 并复用已存在的 APK（`POST /{id}/apk` 可上传现成 APK）。APK 打包/签名需要移植 `backend/module_apk.py`。
- `GET /api/admin/stats` 的 `service_threads` 相关计数在客服模块未建表时记为 0。

## CI

`.github/workflows/backend.yml`：PR / push 改到 `backend-go/**` 时，在 `ubuntu-latest` 跑 `go vet` + `CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build`，产物作为 artifact 上传（14 天），不部署。
