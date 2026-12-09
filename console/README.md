# 小雨电竞 · 运营控制台

独立服务 `xiaoyu-console`：Vue 3 + Arco Design 前端 + FastAPI 后端，跑在 8081。

```
浏览器 ──> :8081  Vue 控制台
App    ──> :8081/api/v1/appearance   开机图 / 默认背景（公开，无需登录）
图片   ──> RainYun 对象存储 11123.cn-nb2.rains3.com
后台其余接口 ──反代──> :8080 211-backend（登录、公告、模块、反馈…）
```

8080 的 `app.py` 一行没动，旧后台 `:8080/admin` 保留当回退。

## 目录

| 路径 | 说明 |
|---|---|
| `backend/app.py` | 后端全部逻辑（配置、素材、反代、SPA 托管） |
| `backend/.env.example` | 环境变量模板，真 `.env` 只放服务器 |
| `web/` | Vue 3 + Vite + Arco 源码 |

## 本地开发

```bash
cd console/web
npm install
npm run dev        # 5173，/api 自动代理到 127.0.0.1:8081
```

## 构建 + 发布

```bash
cd console/web && npm run build                    # 产物 dist/
tar czf - -C dist . | ssh root@189.105.81.196 \
  'rm -rf /opt/xiaoyu-console/static/* && tar xzf - -C /opt/xiaoyu-console/static'
ssh root@189.105.81.196 'systemctl restart xiaoyu-console'
```

后端改动：

```bash
scp backend/app.py root@189.105.81.196:/opt/xiaoyu-console/app.py
ssh root@189.105.81.196 'systemctl restart xiaoyu-console && curl -s localhost:8081/api/v1/health'
```

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/appearance?app_name=xiaoyu` | App 拉外观：`{ver, boot{logo_url,logo_fit,duration_ms,show_text}, bg{portrait_url,tablet_url}, chat{bg_url}, shop_url, notice_tip}` |
| GET | `/api/admin/appearance?app_name=` | 后台读 |
| PUT | `/api/admin/appearance?app_name=` | 后台写，`ver + 1` |
| GET/POST/DELETE | `/api/admin/media` | 素材列表 / 上传（png,jpg,webp ≤8MB）/ 删除 |
| * | `/api/admin/*`（其余） | 原样反代 8080，cookie 透传 |
| GET/POST/DELETE | `/api/admin/service/agents` | 反代 8080：把账号设为客服 / 取消 / 排序在线 |
| GET | `/api/admin/users?q=` | 反代 8080：用户搜索（客服 / 抽奖页用） |
| GET/POST/PUT/DELETE | `/api/admin/lottery/prizes` | 反代 8080：转盘奖品 |
| POST/GET | `/api/admin/lottery/grant`、`/logs` | 反代 8080：发积分/抽奖券、抽奖记录 |

`app_name` 支持 `xiaoyu`、`211`，两套配置互不影响。`shop_url` / `notice_tip` 留空时自动取 8080 的 `app_config`。

## 对象存储

- 桶 `11123`，公读，域名 `https://11123.cn-nb2.rains3.com`
- 上传 key：`xiaoyu/media/<sha12>.<ext>`，`Cache-Control: immutable`
- 凭证只在 `/opt/xiaoyu-console/.env`（600），不要写进仓库

## App 端

`app/.../app211/RemoteAssets.kt`：启动拉一次 appearance，`ver` 变了才重新下载到
`filesDir/remote/`，没网用缓存，没缓存回退内置资源。
`LogoIntro` 用 `boot.logo_url`，`Wallpaper` 用 `bg.*`（用户自定义壁纸仍然优先）。
