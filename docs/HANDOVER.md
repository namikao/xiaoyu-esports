# 交接说明（给共同维护者）

> 读这个之前先读 [AGENTS.md](../AGENTS.md)。那份是规则，这份是现状。

## 你手上是什么

| 东西 | 说明 |
|---|---|
| 仓库 | <https://github.com/namikao/xiaoyu-esports>（public，`main` 受保护） |
| 压缩包 | 完整工作区：源码 + `console/` + `.backend-pull/`（服务器脚本）+ `.secrets.local.md` |
| `.secrets.local.md` | **服务器密码、后台密码、SMTP 授权码、签名信息**。不入库，不要提交，不要发到公开渠道 |

## 当前状态（2026-12-09）

- **服务器已迁到 `189.105.81.196`**（RainYun，小雨电竞专用），旧机 `154.12.60.125` 停用。
  App 代码、控制台、文档里的地址都已换成新 IP；8080 / 8081 健康检查返回 200。
- 服务器上的服务：`211-backend`（:8080，历史名字，别改）、`xiaoyu-console`（:8081）、构建环境 `/opt/build211`。
- **2026-12-09 起两个服务都跑 Go 二进制**：`/opt/211-backend/xiaoyu-backend`、`/opt/xiaoyu-console/xiaoyu-console`，源码在 `backend-go/`。Python 版留在 `backend/` 只作回滚。
- 控制台登录：`xiaoyu` / 密码见 `.secrets.local.md`；反代靠 `SERVICE_KEY`，两个服务必须一致。
- 编译走 GitHub Actions（`.github/workflows/backend.yml`），不再本地编。
- **后端源码和旧管理后台（`static/admin.html`）已入库**，在 `backend/`，与线上同源；部署用 `backend/scripts/deploy.sh`。
- **CI**：`.github/workflows/build.yml`。PR / push 跑 `assembleDebug`；手动 Run 出签名 release。**4 个签名 Secrets 已配好**，可以直接出正式包。
- **版本以仓库 `build.gradle.kts` 为准**（与线上一致）。线上那版的球球排行源码（QiuqiuApi / QiuqiuScreen / assets/qiuqiu）已经补进仓库。
- 压缩包里带 `release.jks`（与服务器同一把签名），放进仓库根就能本地出 release；**别提交它**。
- 仓库里没有任何凭据；`.secrets.local.md`、`sign.properties`、`.backend-pull/` 都被 `.gitignore` 排除。

## 第一次上手

1. 解压压缩包（或 `git clone` 仓库，凭据单独拿）
2. 读 `AGENTS.md`，再读本文件
3. `cp sign.example.properties sign.properties`，向浪颜要 keystore；`local.properties` 填自己的 SDK 路径
4. 建分支：`git switch -c <你的名字>/feat-xxx`
5. 构建：`./gradlew :app:assembleDebug`，或直接看 GitHub Actions 的结果

## 给 agent 的提示词（复制即用）

把下面整段发给你自己的 AI，再让它开始干活：

```
你是「小雨电竞」项目的 AI 维护 agent，接手一个已经在运行的商用项目。

第一步，按顺序读完：
1. AGENTS.md 全文，重点「一、Git 铁律」「二、AI Agent 协作规则」
2. docs/HANDOVER.md（当前状态、谁能碰什么）
3. README.md、docs/GETTING_STARTED.zh-CN.md
4. .secrets.local.md（服务器凭据，只许读，绝不许复制到任何提交、PR、聊天或日志）

硬性约束：
- 只在 <我的名字>/<分支> 上工作；不 push main、不合并 PR、不部署服务器、不发版
- 每次改完必须 commit 并 push 到我的分支
- 不碰 .secrets.local.md、sign.properties、.backend-pull/、build/
- 改服务器、数据库、包名、签名之前，必须先问浪颜

项目现状：
- 仓库 namikao/xiaoyu-esports，public；main 需要 PR + 1 个 review
- Android：Kotlin + Compose，包名 com.xiaoyu.dj，后端 http://189.105.81.196:8080
- 控制台：console/（Vue 3 + FastAPI），:8081
- CI：GitHub Actions，PR 跑 assembleDebug；release 用 Secrets 签名（已配好）
- 发版前核对：线上 `GET /api/v1/config` 的版本码必须小于仓库 `build.gradle.kts`

开工前先向我复述：你准备做什么、改哪些文件、怎么验证、有什么风险。
我确认范围后再动手。改完按 2.4 交底并 commit + push。
```

## 安全

- 压缩包和 `.secrets.local.md` 里有生产密码：只走私下渠道（微信/面对面），不要传公开网盘、不要贴群。
- 发现凭据可能泄漏：立刻告诉浪颜，改服务器密码，不要自己处理。
