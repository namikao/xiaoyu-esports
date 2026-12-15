# 小雨电竞 · 项目维护规范（AGENTS.md）

> 本文件是本仓库的最高协作约定。**任何人（人）和任何 AI Agent（OpenCode、Claude Code、Cursor 等）动这个项目之前，先读完它。**
> 违反「一、Git 铁律」或「二、AI Agent 协作规则」的操作一律视为事故。
>
> 仓库：<https://github.com/namikao/xiaoyu-esports>（**必须保持 private**）
> App 包名 `com.xiaoyu.dj`（定了不许改）；服务器为小雨电竞专用。**管理后台只有一个：`:8081` 控制台**，旧 `:8080/admin` 已下线。

## 〇、团队

| 角色 | 人 | GitHub | 职责 |
|---|---|---|---|
| 主维护 / 发布负责人 | 浪颜 | `@langyannb` | 手机性能一般 → 主要靠 GitHub Actions 构建；合并 `main`、部署服务器、发版 |
| 共同维护 | 朋友（gucinb） | `@gucinb` | 手机性能好 → **本地编译**；功能开发、修 bug、测试；**不能合并 `main`、不能部署、不能发版** |

- 两人**平权开发**：谁都能开分支、开 PR、提改动。
- **只有主维护能合并到 `main`、能构建发版、能上服务器。** 朋友要发布时，把分支推到仓库 + 开 PR，交给浪颜合并发布。
- 仓库权限：朋友给 **Write**（可推送分支、开 PR），不给 Admin。
- 有第三个人加入时，先在这里加一行，再在 GitHub 加 collaborator。

---

## 一、Git 铁律（最重要）

1. **永远不直接改 `main`。** 开工第一件事是从最新 `main` 切新分支。
2. **永远不直接 `git push` 到 `main`。** `main` 只接受 PR 合并。
3. **每次改完必须提交并推送。** 改动完成、验证通过后立即 `git commit` 并 `git push` 到自己的分支，不许把改动晾在本地；一个需求一个提交。推送只推到自己的分支，绝不推 `main`（见第 2 条）。
4. **一个分支只干一件事。** 一个需求一个分支，做完合并、删分支，别复用。
5. **一个提交只干一件事。** 禁止把「改样式 + 修 bug + 升依赖」塞进一个提交。
6. 提交前必须能过构建（见「五、构建与自检」）。构建不过不许提交。
7. 禁止 `git push --force` 到任何共享分支；自己的功能分支要 force 也必须先说明。
8. **分支归人所有。** 分支名带自己的前缀（`lanyan/…`、`<朋友>/…`），只能推自己的分支；要改别人的分支，先问本人。
9. **两个人不能同时改同一个文件。** 开 PR 前先看 `git log --oneline main..` 和开放中的 PR，撞了就在群里说一句，由先开 PR 的人先合并，后来的人 rebase。
10. 每天开工先 `git fetch --prune && git switch main && git pull --ff-only`，不在陈旧的 `main` 上开分支。
11. 任何「删除数据、改服务器、改包名、改签名」的操作，**先在本文件登记的负责人那里确认**（见「七、禁止事项」）。

### 分支命名

| 前缀 | 用途 | 例子 |
|---|---|---|
| `feature/` | 新功能 | `feature/login-redesign` |
| `fix/` | 修 bug | `fix/smtp-from-header` |
| `refactor/` | 不改行为的重构 | `refactor/api-client` |
| `chore/` | 构建、依赖、脚本 | `chore/bump-gradle` |
| `docs/` | 只是文档 | `docs/agents-md` |
| `hotfix/` | 线上急修（从 main 拉） | `hotfix/crash-on-start` |

### 提交信息：Conventional Commits 1.0.0

参考 <https://www.conventionalcommits.org/zh-hans/v1.0.0/>

格式：

```
<type>(<scope>): <一句话说明>

<可选正文：为什么这么改>

<可选脚注：BREAKING CHANGE / 关联 issue>
```

允许的 type：

| type | 含义 |
|---|---|
| `feat` | 新功能 |
| `fix` | 修 bug |
| `docs` | 只改文档 |
| `style` | 格式（不影响逻辑，如缩进、空格） |
| `refactor` | 重构（不改外部行为） |
| `perf` | 性能优化 |
| `test` | 测试 |
| `build` | 构建系统 / 依赖 |
| `ci` | CI 配置 |
| `chore` | 杂项（版本号、脚本） |
| `revert` | 回滚 |

scope 用模块名：`auth`、`posts`、`theme`、`api`、`backend`、`build`、`docs`。

例子：

```
feat(auth): 登录页改成分段切换并支持 QQ 号自动补全
fix(backend): 修正发件人中文名导致的 UnicodeEncodeError
chore(build): 版本号升到 X / Y
docs(agents): 补充服务器运维命令
```

禁止：`update`、`修改一下`、`fix bug`、`.`、`aaa` 这种提交信息。

### 标准流程

```bash
git switch main && git pull --ff-only        # 1. 同步主干
git switch -c feature/login-redesign          # 2. 开新分支
# ... 改代码、构建通过 ...
git add -A && git commit -m "feat(auth): ..." # 3. 改完必须提交
git push -u origin feature/login-redesign     # 4. 必须推送
gh pr create --fill --base main               # 5. 开 PR，等 review
gh pr merge --squash --delete-branch          # 6. 合并（用户点头后）
```

---

## 二、AI Agent 协作规则（两个人怎么一起用 agent）

> 这一节是给**人**看的：两个人各自带自己的 AI 干活，怎么不互相踩。
> 「Agent」指 OpenCode / Claude Code / Cursor / Copilot 等任何能改文件的 AI 工具。

### 2.1 唯一真相：AGENTS.md

- 本文件是**唯一的协作约定**。agent 的任何默认行为（自动 commit、自动推、自动改一堆文件）与这里冲突时，**以本文件为准**，并且要在会话里明确告诉 agent。
- 每次让 agent 动手前，先让它读本文件，再让它复述「它准备遵守哪几条铁律」。agent 没读就改代码，是人的责任。
- 项目的技术细节（包名、构建、接口、服务器）只写在**这一个文件**里，不要在聊天里临时约定，否则另一个人的 agent 看不到。

### 2.2 一人一分支一会话（防互相覆盖）

- 两个人在**各自的机器**上开发，各自 `clone`，**不共用同一个工作目录，不共用同一个分支**。
- 分支名带人名前缀：

| 人 | 分支前缀 | 例子 |
|---|---|---|
| 浪颜 | `lanyan/` | `lanyan/fix-login-crash` |
| 朋友 | `gucinb/` | `gucinb/feat-redeem-page` |

- **一条分支同一时间只属于一个人。** agent 不许切换到、提交到、rebase 别人正在开的分支。
- agent 不许 `git push --force`、不许用 `git reset --hard` 覆盖远程已有提交。要撤销已推的东西，用 `git revert`。

### 2.3 Agent 的权限边界

| 允许 | 禁止（必须人来做或明确授权） |
|---|---|
| 读全部代码、搜文件 | 直接 `git push` 到 `main` |
| 在自己的分支改代码、加测试 | 合并 PR、改仓库设置、改 collaborator |
| 跑本地构建、跑测试、看日志 | 部署服务器、重启服务、改线上数据库 |
| 写 PR 描述、整理 changelog | 构建并发版 APK（只有主维护做） |
| 开草稿 PR | 把服务器密码 / keystore / 授权码写进任何文件 |

- 需要密钥、密码、验证码时：**问人**。不允许 agent 去翻 `.env`、`sign.properties`、`.backend-pull/`，更不能把这些内容打进 commit、PR、issue、聊天截图。

### 2.4 每次改完必须提交并推送，并交底

agent 收工必须给出四件事，然后**立即 `git commit` 并 `git push` 到自己分支**（不许把改动晾在本地）：

1. 改了哪些文件（`git status` + 关键 diff）
2. 为什么这么改（对应哪个需求 / issue）
3. 怎么验证的（构建结果、实际点的页面、接口返回）
4. 没做完 / 有风险的部分

**一个需求一个提交**：一次改动一次 commit，不把一个需求拆成十个碎提交，也不许把多个需求塞进一个提交。提交信息用 Conventional Commits，agent 可起草、人可改。

### 2.5 提交溯源

agent 参与写的提交，在提交信息末尾加一行：

```
Agent: <工具名> <模型>
```

例如 `Agent: OpenCode DeepSeek-V4.1`。目的是出问题时能定位是谁的 agent 改的。

**不要伪造作者。** commit 的 author 必须是实际操作的人：本机 `git config user.name / user.email` 设成你自己，别从别人的提交里抄。

### 2.6 PR 规则（两人都必须走）

- **任何改动进 `main`，必须开 PR。** 朋友开的 PR 由浪颜 review 并合并；浪颜开的 PR 由朋友 review 后，浪颜自己合并。
- **不能自己批自己。** agent 可以帮忙写描述、跑检查，但 review 结论必须由另一个人给出。
- Review 至少检查：能不能构建、有没有动 `applicationId` / 签名 / 数据库、有没有凭据泄漏、有没有把 `.backend-pull/` 或 `build/` 提交进来。
- 合并用 `gh pr merge --squash --delete-branch`，保持 `main` 线性。

> 本仓库已转 **public**，`main` 已开启分支保护（需要 1 个 approving review、禁止 force push、禁止删除分支）。保护对管理员可能不生效，两个人仍须自觉按本节执行。

### 2.7 撞车了怎么办

- 开 PR 前先看：`git fetch --prune`、`gh pr list`、`git log --oneline main..origin/main`。
- 两人改到同一文件：**先提 PR 的人先合并**，后来的人 `git switch main && git pull --ff-only && git switch <自己分支> && git rebase main`，手动解冲突，不要整文件覆盖。
- 线上出问题要回滚：`git revert <commit>` 再走 PR，**禁止 force push**。

### 2.8 固定的 agent 开场白（复制即用）

每次开新会话，把这段发给 agent：

```
你是本仓库的 AI 维护 agent。开工前：
1. 先读仓库根目录的 AGENTS.md 全文，重点「一、Git 铁律」「二、AI Agent 协作规则」；
2. 再读 docs/ 和你要改的模块；
3. 只在 <我的名字>/<分支> 上工作；不许 push main、不许合并 PR、不许部署服务器；
4. 改完先汇报：改了哪些文件、为什么、怎么验证、遗留问题；汇报完立即 commit 并 push 到我自己的分支（一个需求一个提交）。
```

### 2.9 版本号与发版（唯一真相，防止两个人改错版本）

- 版本号**只写在根 `build.gradle.kts`** 的 `managerVersionCode`（整数，每次 +1）和 `managerVersionName`。其他地方一律不写版本号。
- **谁都不许在自己的功能分支里顺手改版本号。** 版本号改动单独一个提交、单独一个 PR：`chore(build): 版本号升到 X / Y`。
- 发版只有一条顺序：
  1. 功能 PR 全部合并进 `main`
  2. 浪颜改版本号（或朋友开版本号 PR，浪颜合并）
  3. 浪颜在 Windows 电脑本地 `scripts\build-apk.ps1` → `assembleRelease`（用 `sign.properties` 签名）
  4. 控制台「版本更新」页上传 APK，填**比线上大的**版本码，发布
- 发版前核对线上：`GET /api/v1/config` 的 `apk_version_code` / `apk_version_name`，仓库版本必须比它大。
- **两个人同时发版是事故**：发版前在群里说「我发版」，发完再说「发完」。
- 线上版本比仓库新时（曾经出现过 1.0.2 在线上、仓库还停在 1.0.1）：**先把线上那版的源码补进仓库并合并，再改版本号**。只改数字不补代码 = 下一版把功能改没。
- 版本号对不上时，以**仓库 `main` 的 `build.gradle.kts`** 为准去查，不要看 APK 文件名猜。

### 2.10 服务器端强制（不靠自觉）

这些不是口头约定，GitHub 会直接拦：

| 机制 | 拦什么 |
|---|---|
| `main` 分支保护 | 不能直推 `main`；必须 PR + 1 个 approving review；`apk`、`version-guard` 两个检查必须绿；禁止 force push / 删分支 |
| **strict（必须基于最新 main）** | 你的分支只要落后 `main`，**合不进去**，GitHub 会要求先 rebase —— 这就是「一个领先一个落后」的解药 |
| `apk` 检查 | 每个 PR 必须 `assembleDebug` 编译通过 |
| `version-guard` 检查 | PR 改了版本号，必须**正好等于 `main + 1`**，且 `build.gradle.kts` **只能改版本那两行**；跳号、倒退、撞号、夹带别的改动直接红 |

管理员（浪颜）可以绕过这些（`enforce_admins=false`），但朋友不行，`@gucinb` 的 PR 一律走完整检查。
### 2.11 新成员上手（朋友第一次用）

1. 接受 GitHub 邀请（Write 权限），`git clone https://github.com/namikao/xiaoyu-esports.git`
2. 装 JDK 21 + Android SDK 37 / Build Tools 37.0.0 + NDK 27.2.12479018 + CMake 3.22.1。浪颜用 Windows 电脑本地编译（`scripts\build-apk.ps1` 或 VSCode 任务，见第五节）；gucinb 的手机能本地 `./gradlew` 编译；GitHub Actions 仅作 PR 编译校验
3. `cp sign.example.properties sign.properties`，向浪颜要 keystore 和密码；`local.properties` 填自己的 SDK 路径。**这两个文件永远不提交。**
4. 开 agent，发上面的开场白
5. 建分支：`git switch -c gucinb/feat-xxx`
6. 改完构建通过 → `git push -u origin <分支>` → `gh pr create --fill`
7. 等浪颜 review 合并；合并后 `git switch main && git pull`，删本地分支

---

## 三、服务器

| 项 | 值 |
|---|---|
| IP | `189.105.81.196`（RainYun，**小雨电竞专用**；旧机 `154.12.60.125` 已停用） |
| SSH | `ssh root@189.105.81.196`，端口 22 |
| SSH 密码 | 见 `.secrets.local.md`（不入库，向浪颜要） |
| 后端目录 | `/opt/211-backend`（`xiaoyu-backend`、`data/211.db`、`.venv`）；**Go 源码在仓库 `backend-go/`，Python 版在 `backend/` 仅作回滚备份** |
| 服务名 | `211-backend`（systemd，**2026-12-09 起跑 Go 二进制** `/opt/211-backend/xiaoyu-backend`；Python 版 `app.py` 留作回滚） |
| 端口 | 8080 |
| 后台 | 只用 `http://189.105.81.196:8081/`（控制台）；`:8080/admin` 已下线，访问会 302 跳到这里 |
| API 文档 | `http://189.105.81.196:8080/openapi.json` |
| 图片/模型网关 | `http://189.105.81.196:5486`（同一台机器，别动） |
| 运营控制台 | `http://189.105.81.196:8081/`，管理密码同 8080；独立服务 `xiaoyu-console`，目录 `/opt/xiaoyu-console`（`app.py`、`static/`、`data/console.db`、`.env`） |
| 对象存储 | RainYun 桶 `11123`，公读 `https://11123.cn-nb2.rains3.com`；控制台传的图都在 `xiaoyu/media/` 下 |

### 控制台（Vue 3 + Arco，8081）

源码在仓库 `console/`（`backend/app.py` + `web/`），部署步骤见 `console/README.md`。

- 只新增：`/api/v1/appearance`（App 拉开机图/默认背景/聊天背景 `chat.bg_url`/玩法背景 `game.*`）、`/api/admin/appearance`、`/api/admin/media`、`/api/admin/apk`（更新包传 `xiaoyu/apk/`，控制台「版本更新」页发布 `apk_*` 配置）
- 其余 `/api/admin/*` 全部 httpx 反代到 8080，**不改 8080 的 app.py**；旧后台 `:8080/admin` **已下线**，`/` 与 `/admin` 302 到控制台
- 图片存对象存储，不占服务器磁盘；`.env` 里的 S3 凭证只放服务器（600），禁止进仓库
- 改后端：`scp console/backend/app.py root@…:/opt/xiaoyu-console/app.py && systemctl restart xiaoyu-console`
- 改前端：`cd console/web && npm run build`，产物同步到 `/opt/xiaoyu-console/static/`

### 常用运维

```bash
systemctl status 211-backend            # 状态
journalctl -u 211-backend -n 80 --no-pager   # 最近日志
journalctl -u 211-backend -f            # 实时日志
systemctl restart 211-backend           # 重启
cp /opt/211-backend/data/211.db /root/211-$(date +%F).db   # 备份数据
```

### 改后端代码的规矩

1. 先备份：`cp app.py app.py.bak-$(date +%Y%m%d-%H%M%S)`
2. 改完必须 `python3 -c "import ast;ast.parse(open('app.py').read())"` 验语法
3. `systemctl restart 211-backend` 后必须 `systemctl is-active` 确认 active
4. 线上验证：`POST /api/v1/health`、以及受影响的接口
5. 改完把新 `app.py` 打包留底到 `/sdcard/Download/DSH-Go/`

### 发信配置（QQ 邮箱）

- 发件邮箱：见 `.secrets.local.md`
- SMTP 授权码：见 `.secrets.local.md`（不是 QQ 登录密码）
- 服务器：`smtp.qq.com`，端口 `465`，SSL
- 已修过的坑：`msg["From"]` 里塞中文必须用 `email.utils.formataddr(("211电竞", mail_user), "utf-8")`，否则 `sendmail` 会 UnicodeEncodeError，而旧的 `except: return False` 会把它吞掉、只报"发送失败"。

---

## 四、App 工程

| 项 | 值 |
|---|---|
| 源码根 | `KernelSU-Style-UI-Kit-0.1.2/`（模板底座） |
| 包名 | `com.xiaoyu.dj`（与 211 的 `com.debuggc` 分开，可同机共存；定了就别再改） |
| namespace | `com.example.kernelsustyleuikit`（不改，改了要动一百多个文件） |
| 当前版本 | 见根 `build.gradle.kts` 的 `managerVersionCode` / `managerVersionName` |
| minSdk | 31 |
| compileSdk / targetSdk | 37（SDK 包名 `platforms;android-37.0`） |
| UI | Jetpack Compose + Material3 + Miuix 双渲染 |
| 导航 | Navigation3（`Routes.kt` / `Navigator.kt`） |
| 后端地址 | `http://189.105.81.196:8080` |

### UI 与动效约定（所有页面统一）

- **玻璃组件**：`app211/HazeGlass.kt` 的 `HazeGlassBox(state = hazeState, ...)`，基于 `dev.chrisbanes.haze 1.7.3`（真实高斯模糊）。`hazeSource` 只挂在 `MainTabs` 的壁纸上，用参数逐层下传，不要新增 CompositionLocal。
  - 首页 / Start / 客服列表 / 设置 都已换；`LiquidGlassBox`（miuix backdrop）仍用于抽奖浮层、私聊气泡这类采不到壁纸层的场景。
  - haze 2.x 要求 Compose 1.12.2，会顶出当前 BOM，**别升 2.x**。
- **背景策略**：
  - 首页 / Start / 客服 / 设置 / 私聊 = **透壁纸**（`hazeSource` 采样），客服另叠 16–18% 淡黑保证白字可读。
  - 抽奖四页（转盘/刮刮乐/盲盒/兑换码）= `GlassBackdrop()` 深色渐变 + 紫/青/金三团缓慢漂移光斑，**不采样壁纸**。
- **预测返回**：用 `androidx.activity.compose.PredictiveBackHandler`，跟手用 `graphicsLayer` 缩放/位移，松手回弹。
  **坑**：SDK 33+ 上同时挂 `BackHandler` 会抢走事件让预测动画失效，高版本只留 `PredictiveBackHandler`，`BackHandler` 仅作 `SDK_INT < 33` 兜底。
- **动效语言**：入场 `scale 0.9→1 + alpha + 8dp`，`spring(dampingRatio = 0.68f, stiffness = StiffnessLow)`；点击统一 `glassClickable`（0.96 回弹）；禁止全大写英文小标签和纯色卡片。
- 每页最多 1–2 个 `rememberInfiniteTransition`（呼吸光/漂移光斑），并遵守系统「移除动画」。

### 盲盒页

外壳为深色玻璃 + 渐变光斑（`BoxScreen.kt` 的 `GlassBackdrop()`），仅保留盒子贴图素材：
`app/src/main/assets/box/` 里的 `box-wrap.webp`、`box-lid.webp`、`box-inside.webp`；
`BoxImage` 仍按原站 3D 盒子的透视画法合成（顶面 / 右侧面 / 正面 / 掀开的盖子）。
不再使用原站的浅色 sky 底图（`sky.webp` 已删除），页面外壳别改回浅色。

### 刮刮乐页

外壳为深色玻璃 + 渐变光斑（`ScratchScreen.kt`），仅保留卡面贴图素材：金框
`app/src/main/assets/box/scratch-card.webp`，银色涂层 `scratch-foil.webp`；刮开逻辑、
“可能中奖”列表都在同一个文件。奖品池由后端 `/api/v1/lottery` 的 `scratch.items` 返回。
刮开阈值 55%，涂层用 Compose `BlendMode.Clear` 擦除；卡面里仍是浅色（原站配色），页面外壳不要改回浅色。

### 后端文件结构（仓库 `backend/`，详见 backend/README.md）

- `app.py`：启动、鉴权、公告、Start 模块、App 配置、反馈、后台管理、静态页。
- `lottery_api.py`：转盘 / 刮刮乐 / 盲盒 / 兑换码及对应后台接口。
- `service_api.py`：客服私信、已读回执、S3 聊天归档、客服后台。
- `module_apk.py` + `module_apk_assets/`：运营模块 APK 生成（`module.keystore` 不入库）。
- `static/admin.html` 已删除；管理统一走 `console/`（:8081）。
- 路由模块从 `app.py` 导入 `db`、`now_iso`、`require_admin`、`require_user` 等工具，`app.py` 末尾 `include_router`。
- 部署：`export XY_PASS=...; bash backend/scripts/deploy.sh`（会语法检查、scp、重启、确认 active）。
- **`ADMIN_PASSWORD` 没有默认值**，线上靠 systemd 的 `Environment=ADMIN_PASSWORD=...`；本地跑必须先 export。
- 部署时 `app.py`、`lottery_api.py`、`service_api.py` 必须一起传，否则启动会 ImportError。

### 内置更新（1.0.1 起）

- 发版：服务器编译出 APK → 控制台「版本更新」页上传 → 填版本名和**比旧版大的版本码** → 发布。
  值存在 8080 `app_config` 的 `apk_version_name` / `apk_version_code` / `apk_force` / `apk_url` / `apk_notes`。
- App 启动请求 `GET /api/v1/version`，`version_code` 大于本机 `BuildConfig.VERSION_CODE` 才提示：
  `force=0` 顶部横幅（可关闭，关掉后该版本不再提示）；`force=1` 弹窗不可关，点 X 退出 App。
- 更新包走对象存储 `xiaoyu/apk/`，`/api/admin/apk` 按内容哈希命名；旧包不会自动删，需要时手动删。
- 强制更新弹窗的 `onDismissRequest` 必须是空实现：系统收起弹窗窗口（锁屏/切后台）也会回调它，
  接到就退 App 会导致黑屏即闪退。

### 兑换码

- 控制台侧边栏「兑换码」页（`/redeems`）生成一次性积分 / 抽奖券卡密，并可查未用 / 已用记录。
- App 首页「福利中心」四宫格（转盘 / 刮刮乐 / 盲盒 / 兑换码）各自开整屏浮层；客服页只留「查排名」入口。
- 后端接口见第六节 `lottery/redeems`，卡密一次性、核销后立即到账。

### 客服聊天（已读回执 + 对象存储归档）

- `service_messages` 有 `read_user` / `read_agent`，`service_threads` 有 `read_user_upto` / `read_agent_upto`；接口回 `read_upto`，App 按 1.2 秒轮询更新自己消息的“已读/未读”。
- App 打开会话时调用 `ServiceUnread.markRead()`，客服页立即刷新，底栏红点不用等 12 秒。
- 每个会话数据库只留最近 300 条；更早的消息每 6 小时归档到对象存储 `xiaoyu/chat/<thread>/`，用 Fernet 加密（密钥由 `SECRET_KEY` 派生），记录在 `service_archives`。
- 桶是公读的，聊天归档**必须保持加密**，禁止上传明文。App 目前只显示最近 300 条，还没有“上拉加载更早”的入口。

### 编译

见「五、构建与自检」：浪颜在 Windows 电脑本地构建（`scripts\build-apk.ps1` / VSCode 任务），`./gradlew` 也可直接跑；GitHub Actions 只保留 PR 编译校验，不再用来出正式包。

---

## 五、构建与自检

### 5.1 本地构建（主路径，浪颜的 Windows 电脑）

环境（均已装在 F 盘，用户环境变量已设置）：`JAVA_HOME=F:\Apps\jdk21`、`ANDROID_HOME=F:\Android\Sdk`（platform 37.0 / build-tools 37.0.0 / ndk 27.2.12479018 / cmake 3.22.1 / platform-tools）、`GRADLE_USER_HOME=F:\OpenChamber-Computer\cache\gradle`、Go `F:\Apps\go`、Node `F:\Apps\node`、adb 连着华为手机（`SEA-AL00`）。

```powershell
# 构建 Release APK（会先编译注入器 andkittyinjector 再打包）
powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1

# 构建并 adb 安装到已连接的手机
powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 -Install

# 仅编译检查（不出包）
powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 -Check -SkipInjector
```

- 注入器（`app/src/main/cpp` → `app/src/main/assets/injector/arm64-v8a/andkittyinjector`）不在 Gradle 里构建，脚本负责用 NDK + CMake 编译后拷进 assets；只改 Kotlin/资源时用 `-SkipInjector` 省时间。
- 临时指向测试后端：`-ApiBase http://...`（对应 CI 的 `xyApiBase`，测试完别留在正式包）。
- `sign.properties` 从 `sign.example.properties` 复制，填 4 项（KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD），**永不提交**（已在 `.gitignore`）。签名 keystore 向浪颜要。
- VSCode：`.vscode/tasks.json` 已配好「构建 Release / 构建并安装到手机 / 仅编译检查 / 构建控制台前端 / Go 交叉编译 / logcat」等任务（终端 → 运行任务）；`.vscode/extensions.json` 推荐扩展（Kotlin、Java、Gradle、Python、Go、Vue 等）。
- 控制台前端：`cd console/web && npm run build`（产物 `dist/`）。Go 后端交叉编译见 `backend-go/README.md`。

### 5.2 GitHub Actions（仅 PR 编译校验）

`.github/workflows/build.yml`：

| 触发 | 构建 | 产物 |
|---|---|---|
| PR / push 到 `main` | `:app:compileReleaseKotlin`（**只验证编译，不出包**） | 无 |
| 手动 Run（`workflow_dispatch`） | `:app:assembleRelease`（用 secrets 签名） | 仅作备用，正式包走本地构建 |

> 用户明确要求：不要 debug 包。PR 只编译；正式包用本地 `scripts\build-apk.ps1`。

首次使用要在仓库 **Settings → Secrets and variables → Actions** 配 4 个 secret：

| Secret | 内容 |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 release.jks` 的输出 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | key 别名 |
| `KEY_PASSWORD` | key 密码 |

命令行配置（keystore 在浪颜手里）：

```bash
base64 -w0 release.jks | gh secret set KEYSTORE_BASE64 -R namikao/xiaoyu-esports
gh secret set KEYSTORE_PASSWORD -R namikao/xiaoyu-esports
gh secret set KEY_ALIAS -R namikao/xiaoyu-esports
gh secret set KEY_PASSWORD -R namikao/xiaoyu-esports
```

- **fork 来的 PR 拿不到 secrets**，所以 PR 只跑 debug（不需要签名）。
- secret 只在 `workflow_dispatch` 的 release 步骤里使用，禁止在别处 echo 出来。
- `maven.aliyun.com` 偶发 502，重跑一次即可。

### 5.2.1 直接 Gradle（gucinb 的机器 / 本地排查）

需要 JDK 21、Android SDK Platform 37、Build Tools 37.0.0、NDK 27.2.12479018、CMake 3.22.1。

```bash
./gradlew :app:assembleDebug      # 不需要签名
./gradlew :app:assembleRelease    # 需要仓库根的 sign.properties
```

`sign.properties` 从 `sign.example.properties` 复制，填 4 项（KEYSTORE_FILE / KEYSTORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD），**永不提交**（已在 `.gitignore`）。签名 keystore 向浪颜要。

### 5.3 服务器构建（旧路径，备用）

`189.105.81.196:/opt/build211`（x86_64，JDK 21，SDK 37），脚本 `build-xiaoyu.sh`。仅当 Actions 不可用时用：

```bash
tar czf - --exclude=./build --exclude=./.gradle --exclude=./app/build . \
  | sshpass -e ssh root@189.105.81.196 'tar xzf - -C /opt/build211/proj-xiaoyu'
sshpass -e ssh root@189.105.81.196 'cd /opt/build211 && bash build-xiaoyu.sh'
scp root@189.105.81.196:/opt/build211/proj-xiaoyu/app/build/outputs/apk/release/*.apk dist/
```

日志 `/opt/build211/build<N>.log`，状态 `/tmp/build.status`（`BUILD_RC_0` 成功）。

### 5.4 提交前自检

1. CI 绿，或本地 `scripts\build-apk.ps1 -Check` / `./gradlew :app:assembleDebug --no-daemon` 通过
2. 装机后能打开、登录页能渲染、四 tab 能切
3. 后端改动：`/api/v1/health` 200、受影响接口实测

### 5.5 装机（浪颜的手机）

电脑已用 adb 连着华为手机（`SEA-AL00`），直接：

```powershell
adb install -r app\build\outputs\apk\release\xiaoyu_v*_*-release.apk   # 或 scripts\build-apk.ps1 -Install
```

以前在手机上 chroot 装机的命令仅作历史记录：`cp dist/... /proc/1/root/data/local/tmp/new.apk` + `chroot /proc/1/root /system/bin/pm install -r ...`。朋友用自己的电脑可以直接 `adb install -r`。

---

## 六、接口约定（后端已实现）

| 接口 | 说明 |
|---|---|
| `POST /api/v1/auth/send_code` | `{email}` → `{ok, sent, avatar, dev_code?}`；`sent:false` 时才回 `dev_code` |
| `POST /api/v1/auth/register` | `{email, password, nick, code}` → `{token, user}` |
| `POST /api/v1/auth/login` | `{email, password}` → `{token, user}` |
| `GET /api/v1/auth/me` | 需 `Authorization: Bearer <token>` |
| `GET /api/v1/service/agents` | 客服列表（带 token 时多回 `me.is_agent`） |
| `GET/POST /api/v1/service/chat` | 用户 ↔ 客服私信，`?agent_id=&after_id=` 轮询 |
| `GET /api/v1/lottery` | 转盘配置 + 我的积分/抽奖券/能否签到 + 中奖名单 `winners` |
| `POST /api/v1/lottery/checkin` | 每日签到 +10 积分（同一天只能一次） |
| `POST /api/v1/lottery/draw` | `{mode:"free"\|"paid"}`，服务端抽（免费盘扣积分，收费盘扣券） |
| `POST /api/v1/lottery/scratch` | 刮刮乐：每天首次免费（`lottery_scratch_free_daily`），之后扣券；奖品池 `mode='scratch'` |
| `GET /api/v1/box`、`POST /api/v1/box/open` | 潮玩盲盒：一轮 `lottery_box_size` 盒，服务端预埋奖品；每拆一盒扣 `lottery_box_cost` 张券 |
| `GET/POST/PUT/DELETE /api/admin/lottery/prizes` | 后台配奖品（权重 / 类型 / 排序；卡密类奖品用 `pool_name` + `pool_project` 选卡密池） |
| `GET /api/admin/lottery/pools` | 卡密池列表（`(name, project)` 聚合的 unused / used / total） |
| `POST /api/admin/lottery/grant` | `{user_id, points, tickets}` 后台发放 |
| `POST /api/admin/lottery/redeems` | `{kind:"points"\|"tickets", value, count, batch}` 生成一次性兑换码 |
| `GET /api/admin/lottery/redeems?used=0\|1\|all` | 查兑换码使用情况 |
| `POST /api/v1/lottery/redeem` | `{code}` 客户端兑换积分 / 抽奖券，一次性 |
| `GET /api/admin/lottery/logs` | 抽奖记录 |
| `GET /api/v1/service/inbox`、`POST /api/v1/service/inbox/reply` | 客服本人（被设为客服的账号）的会话与回复 |
| `GET /api/admin/users`、`POST/DELETE /api/admin/service/agents` | 后台把账号设/撤为客服、排序、在线 |
| `GET /api/v1/config` | App 配置（`shop_url`、`notice_tip`、`tutorial_url`、`tutorial_mirror_url` 等；破晓教学有两个入口：「直接看」用 `tutorial_mirror_url`（托管播放页 `http://189.105.81.196:8081/tutorial.html`），「网盘」用 `tutorial_url`（小飞机网盘）；任一留空就隐藏对应 chip，都空则 Start 页入口整块隐藏） |
| `GET /api/v1/version` | App 内置更新：`{version_code, version_name, force, url, notes}`，值来自 `app_config` 的 `apk_*` 键 |
| `POST /api/admin/smtp` | `{user, pass, host, port}` 配发信 |
| `POST /api/admin/smtp/test` | `{to}` 测试发信，失败会回真实原因 |

约定：只支持 QQ 邮箱；邮箱前缀必须是 5–12 位纯数字 QQ 号；验证码 6 位、10 分钟有效、同邮箱 60 秒冷却。

已下线：开黑动态（`posts` / `post_likes`）、旧设备聊天（`chat_threads` / `chat_messages`），别再恢复；客服聊天只走 `service_*`。

**卡密模型（2026-12-10 定稿，别再改回双入口）**：
- 卡密**只在控制台「卡密管理」（`/cards`）导入**，`名称 + 项目` 组成一个「卡密池」（如 破晓天卡 · 破晓）。
- 抽奖奖品类型选卡密时，只从「卡密池」下拉里选池（`lottery_prizes.pool_name/pool_project`），**奖品表单里不再有卡密输入框**。
- 发奖顺序：`pool_name` 非空 → 只取该池；否则老 `prize_id` 绑定；否则通用池（`prize_id = 0`）。**池空不会串到别的池**。
- 批量能力：多选删除（只删未使用）、清空已用、批量改项目、导出 txt。

---

## 七、禁止事项

- 禁止把 `*.jks`、`sign.properties`、`.venv/`、`build/`、`.backend-pull/` 提交进仓库
- 禁止在 `main` 上直接提交（见第一节）
- 禁止改 `applicationId`（一改就得卸载重装，用户数据全丢）
- 禁止在没备份的情况下改服务器 `app.py` 或删数据库
- 禁止把服务器密码、授权码贴到公开渠道（本仓库必须保持 **private**；一旦转公开，必须先把本文件第三节的凭据删掉并改密码）
- 禁止两个人共用同一条分支、同一个工作目录开发
- 禁止把姓名、邮箱、密码、keystore 内容贴进 PR / issue / 聊天截图
- 禁止 agent 自行合并 PR、自行部署服务器、自行构建发版（见第二节 2.3）

---

## 八、排障备忘

| 症状 | 先查 |
|---|---|
| App 显示「测试验证码」 | 后端 `GET /api/admin/smtp` 是否 `configured:true`；`journalctl -u 211-backend` 里 `[mail] send failed` 那行 |
| 点获取验证码提示"已注册" | 该邮箱已注册，走登录 tab |
| 装机失败 | 包名是否 `com.xiaoyu.dj`、签名是否与已装版本一致（不一致只能卸载重装） |
| Gradle OOM | 加 `-Xmx1536m --no-daemon`，或减 worker |
| dpkg 装 JDK 报 `man1` 不存在 | `mkdir -p /usr/share/man/man1 && dpkg --configure -a` |
