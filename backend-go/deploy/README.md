# 切换到 Go 后端 / 回滚

两个脚本，只做 8080 后端（`211-backend`）的切换；**8081 控制台不在本方案里**。

| 脚本 | 作用 |
| --- | --- |
| `switch-to-go.sh` | 下载 CI 产物 → 备份 → 换 systemd unit → 重启 → 逐条验接口，失败自动回滚 |
| `rollback-to-python.sh` | 恢复切换前 unit → 重启 → 验 health 200 |

密码一律走环境变量（`XY_PASS` / `SERVICE_KEY` / `ADMIN_PASSWORD`），来源见本地 `.secrets.local.md`，**不写进仓库、不写进脚本**。

## 切换前检查表

按顺序确认，任何一项不满足就别切：

- [ ] `SERVICE_KEY` 三方一致：`switch-to-go.sh` 的 `$SERVICE_KEY` = 线上 8080 unit 里的值 = `/opt/xiaoyu-console/.env` 的 `SERVICE_KEY`。不一致时 8081 控制台的 `/api/admin/*` 反代会 401。
- [ ] `ADMIN_PASSWORD` 与线上 8080 当前值一致（Go 版和 Python 版都没有默认值，缺了拒绝启动）。
- [ ] CI 最近一次 `backend-go` workflow 在 `main` 上是成功状态；产物 `xiaoyu-backend` 可下载。
- [ ] 先 `ssh root@189.105.81.196 'systemctl cat 211-backend'` 看一眼现有 unit：脚本会保留除 `ExecStart`/`WorkingDirectory`/`SERVICE_KEY` 以外的行；若用了 `EnvironmentFile=`，里面的同名变量优先级更高，确认它没有把 `ADMIN_PASSWORD` 覆盖成别的值。
- [ ] 线上 DB 已备份：脚本会自动做 `/root/211-go-switch-<时间>.db`（sqlite 在线备份），另外手上有前一日的 `/root/211-YYYY-MM-DD.db` 更稳。
- [ ] 确认 `211-backend` 当前是 active，且 `curl http://127.0.0.1:8080/api/v1/health` 返回 200（脚本会预检）。
- [ ] 服务器磁盘至少留几百 MB（二进制约 10MB + DB 备份）。
- [ ] 知道回滚命令：`export XY_PASS=...; bash backend-go/deploy/rollback-to-python.sh`。
- [ ] 选个低峰时段：`systemctl restart` 会让 8080 中断几秒，App 会短暂请求失败。
- [ ] **8081 控制台不一起切**：Go 版控制台二进制 `xiaoyu-console` 虽在同一个 artifact 里，但本脚本不动 8081。8081 继续跑 `console/backend/app.py`（独立服务 `xiaoyu-console`），它只把 `/api/admin/*` 反代到 8080，Go 版 8080 兼容同一套接口和 `X-Service-Key`。要切 8081 是另一件事（需要静态产物 `console/web/dist`、`.env`、以及 S3 配置核对），别在本次顺手做。
- [ ] 确认没有别的会话/任务在同时动 `211-backend` 或 `211.db`。

## 脚本做了什么（switch-to-go.sh）

1. 校验环境变量与本地命令（`gh` 已登录、`sshpass`、`scp`、`python3`）。
2. 预检：unit 和 `app.py` 存在、服务 active、切换前 health 200。
3. 用 `gh run list -w backend-go --branch main --status success` 取最新成功 run，`gh run download -n backend-bin` 下载产物并取 `xiaoyu-backend`，检查 ELF 头。
   - 当前 `.github/workflows/backend.yml` 的 artifact 名是 `xiaoyu-backend-<sha>`。脚本先试 `backend-bin`，失败会自动从该 run 的产物里找含 `xiaoyu-backend` 的那个。要么把 workflow 里的 name 改成 `backend-bin`，要么依赖这个兜底。
4. 备份：`app.py.bak-go-<时间>`、`211-backend.service.bak-go-<时间>`（**只在 unit 还没指向 Go 时备份**，重复执行不会拿 Go unit 覆盖 Python 备份）、`/root/211-go-switch-<时间>.db`（sqlite `backup()` 在线快照，服务运行中也一致）。
5. 从线上 unit 生成新 unit：`ExecStart=/opt/211-backend/xiaoyu-backend`、`WorkingDirectory=/opt/211-backend`，保留原有 `ADMIN_PASSWORD`/`DB_PATH`/其他配置，写入 `SERVICE_KEY`（缺失的项补在 `[Service]` 段内）。
6. `scp` 到 `xiaoyu-backend.new` 再 `mv`（避免覆盖运行中的二进制报 `Text file busy`），`daemon-reload`、`restart`、轮询 `is-active`。
7. 逐条 `curl` 校验：`/api/v1/health`、`/config`、`/announcements`、`/version` 都必须 200（各有 10 次重试）；最后确认 `MainPID` 的 `/proc/<pid>/exe` 就是 `/opt/211-backend/xiaoyu-backend`。

任一步失败 → 自动 `cp` 最新的、含 `uvicorn` 的 unit 备份回去，`daemon-reload && restart`，再验 health；自动回滚也失败就打印 journalctl 命令并以非 0 退出。

幂等：重复执行只会多一份带时间戳的备份，unit 内容相同，二进制用 `mv` 替换；不会因为「备份了 Go unit」而破坏回滚点。

## 回滚

触发条件（满足任一就回滚）：

- 切换脚本报告 `FAIL`/主进程不是 `xiaoyu-backend`（脚本会自动回滚）。
- 切换后 App 出现 5xx、接口字段缺失、登录/后台异常，且 `journalctl -u 211-backend` 能看到 panic。
- DB 迁移/读写异常，或数据看起来不对（先回滚，再查备份）。
- 控制台 8081 的 `/api/admin/*` 全部 401/503（优先怀疑 `SERVICE_KEY` 或 8080 不可达）。

手动回滚：

```bash
export XY_PASS='...'
bash backend-go/deploy/rollback-to-python.sh
```

回滚脚本的行为：

- 找到最新的、内容含 `uvicorn` 的 `211-backend.service.bak-go-*` 直接恢复（保留线上原始 `ExecStart`、venv 路径等，最稳）。
- 找不到备份时才就地改：`ExecStart=/opt/211-backend/.venv/bin/uvicorn app:app --host 0.0.0.0 --port 8080`，并删除 `Environment=SERVICE_KEY=`。
- 注意：Python 版 `backend/app.py:245` **其实也读 `SERVICE_KEY`**，8081 控制台反代依赖它。所以恢复备份时如果备份里本来有 `SERVICE_KEY` 就保留；只有备份里没有时才清掉。删掉它会让 8081 的后台接口 401。
- 最后 `daemon-reload && restart`，验证 `is-active`、`ExecStart` 含 uvicorn、`/api/v1/health` 返回 200。

## 已知差异（切之前先认）

- **JSON 尾部多一个 `\n`**：Go 用 `json.Encoder.Encode`，响应体末尾多一个换行。标准 JSON 客户端无感，拿字符串精确比对/算哈希的会不同。
- **HTML 转义**：Go 的 `encoding/json` 默认把 `<`、`>`、`&` 转成 `\u003c`、`\u003e`、`\u0026`。Python/FastAPI 原样输出。解析 JSON 后等价，但直接比对原始字节会不同（公告/配置里出现 `&` 时最明显）。
- **404 是纯文本**：Go `net/http` 的 mux 未命中返回 `404 page not found`（`text/plain`）；Python 版是 `{"detail":"Not Found"}`。App 只要判断状态码就不受影响。
- 接口覆盖以 `backend-go/README.md` 和 `backend-go/internal/api/api.go` 的 `Routes()` 为准；上线前把 App/控制台实际用到的接口（尤其抽奖、客服、用户）对着已注册路由过一遍，缺的别切。
- 上传 `.so` 后的共享 APK 重建仍未移植（Go 只保存 SO），依赖该功能的运营流程先别切。

## 不做的事

- 不 `git commit`、不自动执行、不建议在 CI 里跑这两个脚本。
- 不切 8081 控制台。
- 不删除 Python 版任何文件；回滚只依赖 unit 备份和原 `app.py`（备份额外留一份）。
