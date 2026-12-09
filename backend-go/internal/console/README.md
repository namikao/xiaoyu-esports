# internal/console — 8081 运营控制台后端（Go）

`console/backend/app.py`（FastAPI）的 Go 移植，跑成**独立服务**，端口 8081。
8080 是另一个进程（`cmd/server`），控制台只把 `/api/admin/*` 反代过去。

```
浏览器 ──> :8081  Vue 控制台（静态产物）
App    ──> :8081/api/v1/appearance   开机图 / 默认背景 / 聊天 & 玩法底图（公开）
图片   ──> RainYun 对象存储 11123.cn-nb2.rains3.com
其余 /api/admin/* ──反代（带 X-Service-Key）──> :8080
```

## 文件

| 文件 | 内容 |
|---|---|
| `console.go` | 配置、路由、SQLite 建表、`/api/v1/health`、8080 配置缓存 |
| `auth.go` | 控制台独立登录（cookie `sid`，7 天）、中间件 |
| `appearance.go` | 外观读写、默认值叠加、`/api/v1/appearance` 公开接口 |
| `media.go` | 素材列表 / 上传（S3）/ 删除、S3 客户端、文件名清洗 |
| `apk.go` | 更新包上传（`xiaoyu/apk/xiaoyu-<sha12>.apk`） |
| `proxy.go` | `/api/admin/*` 反代 8080 |
| `static.go` | 前端托管：静态文件 + SPA 回退 `index.html` |

入口：`cmd/console/main.go`。

## 环境变量

与 `console/backend/.env.example` 完全一致；工作目录有 `.env` 会先加载（不覆盖已有变量）。

| 变量 | 默认 |
|---|---|
| `UPSTREAM` | `http://127.0.0.1:8080` |
| `DB_PATH` | `data/console.db` |
| `STATIC_DIR` | `../console/web/dist` |
| `CONSOLE_USER` | `xiaoyu` |
| `CONSOLE_PASS` | **无默认值**，空则不接受登录（仓库里不写密码） |
| `SERVICE_KEY` | 空；非空时反代请求带 `X-Service-Key` |
| `S3_ENDPOINT` / `S3_BUCKET` / `S3_REGION` | `https://cn-nb2.rains3.com` / `11123` / `cn-nb2` |
| `S3_KEY` / `S3_SECRET` | 空（空则上传报「对象存储没配置」） |
| `S3_PREFIX` | `xiaoyu/media` |
| `PUBLIC_BASE` | `https://11123.cn-nb2.rains3.com` |
| `CONSOLE_ADDR` | `:8081`（本地测试用来换端口，服务器不用设） |

## 跑起来

```bash
cd backend-go
go run ./cmd/console                        # 起在 :8081
curl -s localhost:8081/api/v1/health        # {"ok":true,"upstream":true,"storage":false}
```

数据库和 Python 版同构（`media` / `appearance` 两张表），线上 `console.db` 可以直接复用。

## 和 Python 版的行为差异

- 登录：`username` 留空时按 `CONSOLE_USER` 处理（前端登录页只收密码），带了用户名就必须匹配；
  其余校验、cookie 属性、会话时长一致（会话在内存，重启要重登，同 Python）。
- `PUT /api/admin/appearance` 的 `duration_ms` 越界回 **400**（Python 是 Pydantic 的 422）；
  缺字段沿用默认值，整体覆盖旧配置的语义一致。
- 素材上传缺 `file` 字段回 **400**（Python 是 422）。
- 反代请求体上限 32MB，超出回 400（控制台的反代接口都是小 JSON；素材 / APK 走本地，不经过反代）。
- 其余状态码、错误文案（中文 `detail`）、返回字段与 Python 版一致。

## 依赖

`modernc.org/sqlite`（已在 `go.mod`）+ `github.com/aws/aws-sdk-go-v2`（`aws` / `credentials` / `service/s3`）。
aws SDK 的 `require` 由整合阶段统一 `go mod tidy` 加，本目录没动 `go.mod`。

## 没实现 / 要注意

- S3 上传只用本地假响应验证过请求形状（虚拟主机风格 `https://11123.cn-nb2.rains3.com/<key>`），
  没有对真实桶跑过，上线前传一张图确认。
- 会话表不做过期清理（同 Python，量小无所谓）。
- 服务没有优雅退出、访问日志、限流（Python 版也没有）。
