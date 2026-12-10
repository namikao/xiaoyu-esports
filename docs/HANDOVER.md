# 交接说明（给共同维护者）

> 读这个之前先读 [AGENTS.md](../AGENTS.md)。那份是规则，这份是现状。
> 最后更新：2026-12-10，`main` = `5bff089`

## 你手上是什么

| 东西 | 说明 |
|---|---|
| 仓库 | <https://github.com/namikao/xiaoyu-esports>（public，`main` 受保护：需 PR + 1 review + `apk`/`guard` 检查） |
| 服务器 | `189.105.81.196`，SSH 密码在 `.secrets.local.md` |
| `.secrets.local.md` | **服务器密码、控制台密码（xiaoyu/123456）、SMTP 授权码、签名信息**。不入库、不提交、不外传 |

## 现在跑的是什么（2026-12-10）

| 部分 | 状态 |
|---|---|
| 后端 :8080 | **Go 二进制** `/opt/211-backend/xiaoyu-backend`，源码 `backend-go/`（Python 版 `backend/` 只作回滚） |
| 控制台 :8081 | **Go 二进制** `/opt/xiaoyu-console/xiaoyu-console` + Vue 静态，登录 `xiaoyu` / 见 secrets |
| App | `1.0.2 (129)`，包名 `com.xiaoyu.dj`，minSdk 31 |
| CI | PR 只跑 `compileReleaseKotlin`；**正式包只在手动 Run `build.yml` 时产出**（不要 debug 包） |
| 签名 Secrets | 4 个已配好，可直接出手签正式包 |

## 这一轮（12-09 ~ 12-10）做了什么

1. **管理后台重构**：手机/电脑自适应（手机抽屉导航 + 卡片列表），旧 `:8080/admin` 下线（302 到 8081），品牌统一小雨。
2. **后端迁 Go**：67 个接口与 Python 逐条对齐、线上库对拍零语义差异后切换。
3. **首页改版**：抽奖入口从客服页搬到首页「福利中心」四宫格（转盘/刮刮乐/盲盒/兑换码），客服页只留「查排名」。
4. **液体玻璃**：引入 `haze 1.7.3`，首页 / Start / 客服 / 设置全部真模糊；抽奖四页用深色渐变 + 漂移光斑（不采壁纸）。
5. **预测返回**：`PredictiveBackHandler` 已接在抽奖四页和私聊（跟手缩小/后移，松手回弹）。
6. **卡密系统**：「卡密管理」导入 `名称 + 项目` 成池，抽奖奖品只选池；支持多选删除、清空已用、改项目、导出 txt。
7. **客服聊天**：发图（相册选图→上传→缩略图→全屏，长按保存）、撤回、长按复制/保存、转场动画。
8. **用户管理**：控制台 `/users`，搜索、改积分/券、封禁（封禁后旧 token 立即失效）、重置密码、删除。
9. **真实在线**：App 前台 45s 心跳，后端按 `last_seen_at < 90s` 判定，不再假在线。

## UI/动效约定（改界面必看）

- 玻璃统一用 `HazeGlassBox`（`app211/HazeGlass.kt`）；`hazeState` 从 `MainTabs` 挂在壁纸上下传。
- 背景：首页/Start/客服/设置/私聊透壁纸；抽奖四页是 `GlassBackdrop()` 深色渐变+光斑。
- 预测返回：SDK 33+ **不要**同时挂 `BackHandler`，会抢事件。
- 入场统一 `scale 0.9→1 + alpha + 8dp`，spring 0.68/Low；点击 `glassClickable`。

## 已知遗留

- APK versionCode 还是 129（多次覆盖安装没问题，下个版本发版前要 +1）。
- 服务器 `/opt/xiaoyu-console` 堆了 7 个 `static.bak-*` 备份目录，磁盘 79%，可以清。
- 账号里有测试积分/抽奖券和几条测试卡密；测试奖品已禁用。
- 低端机 / Android 10（SEA-AL00）跑不了（minSdk 31），只有 13+ 能看到预测返回手势动画。
- 从 GitHub Actions 拉 APK 在国内很慢，必要时走服务器 `static/apk/` 中转。

## 第一次上手

1. `git clone https://github.com/namikao/xiaoyu-esports.git`
2. 读 `AGENTS.md`，再读本文件
3. `cp sign.example.properties sign.properties`，向浪颜要 keystore；`local.properties` 填自己的 SDK 路径
4. `git switch -c gucinb/feat-xxx`
5. 构建：`./gradlew :app:assembleDebug`（本地验）或看 CI

## 给 agent 的提示词（复制即用）

```
你是「小雨电竞」项目的 AI 维护 agent，接手一个已经在运行的商用项目。

第一步，按顺序读完：
1. AGENTS.md 全文，重点「一、Git 铁律」「二、AI Agent 协作规则」「UI 与动效约定」
2. docs/HANDOVER.md（当前状态、这一轮做了什么、遗留）
3. README.md、docs/GETTING_STARTED.zh-CN.md
4. .secrets.local.md（服务器凭据，只许读，绝不许复制到任何提交、PR、聊天或日志）

硬性约束：
- 只在 gucinb/<分支> 上工作；不 push main、不合并 PR、不部署服务器、不发版
- 每次改完必须 commit 并 push 到我的分支
- 不碰 .secrets.local.md、sign.properties、release.jks、.backend-pull/、build/
- 改服务器、数据库、包名、签名之前，必须先问浪颜
- 界面改动必须沿用 HazeGlassBox / GlassBackdrop / glassClickable / PredictiveBackHandler 那套（见 AGENTS.md）

项目现状：
- 仓库 namikao/xiaoyu-esports，public；main 需 PR + 1 review
- Android：Kotlin + Compose，包名 com.xiaoyu.dj，后端 http://189.105.81.196:8080
- 后端与控制台都是 Go 二进制；控制台 :8081，登录 xiaoyu
- CI：PR 只编译；正式包只在手动 Run build.yml 时产出
- App 版本 1.0.2 (129)

开工前先向我复述：你准备做什么、改哪些文件、怎么验证、有什么风险。
我确认范围后再动手。改完按 2.4 交底并 commit + push。
```

## 安全

- `.secrets.local.md` 里有生产密码：只走私下渠道，不要传公开网盘或群。
- 发现凭据可能泄漏：立刻告诉浪颜，改服务器密码，不要自己处理。
