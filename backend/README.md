# 后端（211-backend，:8080）

线上跑在 `189.105.81.196:/opt/211-backend`，systemd 服务名 `211-backend`。
仓库里这份和线上同源，改完走 PR，合并后由浪颜部署。

## 结构

| 文件 | 作用 |
|---|---|
| `app.py` | 启动、鉴权、公告、Start 模块、App 配置、反馈、后台管理、静态页 |
| `lottery_api.py` | 转盘 / 刮刮乐 / 盲盒 / 兑换码及后台接口 |
| `service_api.py` | 客服私信、已读回执、S3 聊天归档、客服后台 |
| `module_apk.py` | 运营用的模块 APK 生成 |
| `static/admin.html` | 旧管理后台（`:8080/admin`），控制台 `console/` 是新的 |
| `module_apk_assets/` | apksigner 与模块模板；`module.keystore` **不入库**（见 `.secrets.local.md`） |
| `requirements.txt` | Python 依赖（与线上 `.venv` 对齐） |

## 环境变量

| 变量 | 必填 | 说明 |
|---|---|---|
| `ADMIN_PASSWORD` | **是** | 后台管理密码。仓库**没有默认值**，不设就启动失败 |
| `DB_PATH` | 否 | SQLite 路径，默认 `data/211.db` |
| `SMTP_PASS` | 否 | QQ 邮箱授权码；也可以走 `POST /api/admin/smtp` 存 DB |

## 本地跑

```bash
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
export ADMIN_PASSWORD=自己定一个
.venv/bin/uvicorn app:app --host 127.0.0.1 --port 8080
```

## 部署

```bash
export XY_PASS='<服务器 SSH 密码，见 .secrets.local.md>'
bash scripts/deploy.sh
```

脚本会：语法检查 → scp 四个 `.py` + `static/admin.html` → 重启 → 确认 active。
**改动数据库结构或删数据前先备份**：

```bash
ssh root@189.105.81.196 'cp /opt/211-backend/data/211.db /root/211-$(date +%F).db'
```

## 注意

- `*.bak`、`data/`、`.venv/`、`module_apk_assets/module.keystore` 都不进仓库。
- `app.py`、`lottery_api.py`、`service_api.py` 三个必须一起部署，少一个会 ImportError。
