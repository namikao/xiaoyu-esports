# 小雨电竞

Android 客户端 + 运营控制台，私有项目。

| 部分 | 位置 | 技术栈 |
|---|---|---|
| App | `app/` | Kotlin · Jetpack Compose · Material3 / Miuix |
| 运营控制台 | `console/` | Vue 3 · Arco Design · FastAPI |
| 后端 | `backend/`（与线上 `/opt/211-backend` 同源） | FastAPI · SQLite |

- 包名 `com.xiaoyu.dj`（与 211 电竞的 `com.debuggc` 分离，可同机共存）
- 后端地址 `http://189.105.81.196:8080`，控制台 `:8081`

## 开始之前先读

**[AGENTS.md](AGENTS.md) —— 本项目的最高协作约定，人和 AI Agent 都必须先读。**

它包含：Git 铁律、双人 + AI Agent 协作规则、服务器与凭据位置、构建发版流程、接口约定、禁止事项。

## 快速上手

```bash
git clone https://github.com/namikao/xiaoyu-esports.git
cd xiaoyu-esports
cp sign.example.properties sign.properties   # 向维护者要 keystore 与密码，勿提交
./gradlew :app:assembleDebug                 # 需 JDK 21 + Android SDK 37
```

- 后端部署：`backend/README.md`
- 环境要求与模板说明：`docs/GETTING_STARTED.zh-CN.md`
- 控制台：`console/README.md`

## 协作

- `main` 只接受 PR；一个需求一个分支（`<名字>/<类型>-<简述>`）。
- 任何 PR 需要另一个人 review 后合并。
- 提交信息用 Conventional Commits。

## 许可证

见 [LICENSE](LICENSE)。
