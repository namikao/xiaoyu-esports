#!/usr/bin/env bash
# 把线上 211-backend 从 Go 二进制回滚到 Python（uvicorn）。
#
# 优先恢复切换前备份的 systemd unit（文件名含 uvicorn 的最新 .bak-go-*）；
# 没有备份时就地改 ExecStart、清掉 SERVICE_KEY（仅 Python 版才这么干）。
# 只动 8080，8081 控制台不动。
#
# 用法：
#   export XY_PASS='...'   # 服务器 root 密码，见本地 .secrets.local.md
#   bash backend-go/deploy/rollback-to-python.sh
#
# 可选覆盖：XY_HOST=root@其他IP
set -euo pipefail
umask 077

HOST="${XY_HOST:-root@189.105.81.196}"
APP_DIR="/opt/211-backend"
UNIT_NAME="211-backend"
UNIT="/etc/systemd/system/$UNIT_NAME.service"
API="http://127.0.0.1:8080"

: "${XY_PASS:?先 export XY_PASS（见 .secrets.local.md）}"
command -v sshpass >/dev/null || { echo "缺少命令: sshpass"; exit 1; }

export SSHPASS="$XY_PASS"
ssh_() { sshpass -e ssh -o StrictHostKeyChecking=accept-new "$HOST" "$@"; }

echo "== 1/4 检查当前状态"
ssh_ "test -f '$UNIT'" || { echo "服务器上找不到 $UNIT"; exit 1; }
if ssh_ "systemctl show -p ExecStart '$UNIT_NAME' | grep -q uvicorn"; then
  echo "   已经是 Python 版，只做健康检查"
else
  echo "== 2/4 找切换前的 unit 备份"
  BAK="$(ssh_ "ls -1t '$UNIT'.bak-go-* 2>/dev/null | xargs -r grep -l uvicorn | head -1" || true)"
  if [ -n "$BAK" ]; then
    echo "   恢复: $BAK"
    ssh_ "cp -p '$BAK' '$UNIT'"
    # 切换前的 unit 若本来没有 SERVICE_KEY 就确保没有；若有则保留（8081 控制台反代依赖它，
    # Python 版 backend/app.py:245 同样会读 SERVICE_KEY）。
    ssh_ "grep -q '^Environment=\"\\?SERVICE_KEY=' '$BAK' || sed -i '/^Environment=\"\\?SERVICE_KEY=/d' '$UNIT'"
  else
    echo "   没有 unit 备份，就地改回 uvicorn 并移除 SERVICE_KEY"
    ssh_ "test -x '$APP_DIR/.venv/bin/uvicorn'" || { echo "找不到 $APP_DIR/.venv/bin/uvicorn，无法生成 Python 版启动命令"; exit 1; }
    ssh_ bash -s -- "$APP_DIR" "$UNIT" <<'REMOTE'
set -euo pipefail
APP_DIR="$1"; UNIT="$2"
python3 - "$APP_DIR" "$UNIT" <<'PY'
import re, sys
app_dir, unit = sys.argv[1:3]
lines = open(unit, encoding="utf-8").read().splitlines()
out = [l for l in lines if not re.match(r'\s*Environment="?SERVICE_KEY=', l)]
execline = f"ExecStart={app_dir}/.venv/bin/uvicorn app:app --host 0.0.0.0 --port 8080"
out = [execline if l.strip().startswith("ExecStart=") else l for l in out]
start = next(i for i, l in enumerate(out) if l.strip() == "[Service]")
if not any(l.strip().startswith("ExecStart=") for l in out):
    out.insert(start + 1, execline)
if not any(l.strip().startswith("WorkingDirectory=") for l in out):
    out.insert(start + 1, f"WorkingDirectory={app_dir}")
open(unit, "w", encoding="utf-8").write("\n".join(out) + "\n")
PY
REMOTE
  fi

  echo "== 3/4 daemon-reload + restart"
  ssh_ "systemctl daemon-reload && systemctl restart '$UNIT_NAME'"
  active=0
  for _ in $(seq 1 15); do
    if ssh_ "systemctl is-active --quiet '$UNIT_NAME'"; then active=1; break; fi
    sleep 1
  done
  [ "$active" = 1 ] || { ssh_ "journalctl -u '$UNIT_NAME' -n 40 --no-pager" || true; echo "!! Python 版没起来，人工检查"; exit 1; }
  ssh_ "systemctl show -p ExecStart '$UNIT_NAME' | grep -q uvicorn" || { echo "!! ExecStart 还不是 uvicorn"; exit 1; }
fi

echo "== 4/4 健康检查"
ok=0
for _ in $(seq 1 10); do
  code="$(ssh_ "curl -s --max-time 5 -o /dev/null -w '%{http_code}' '$API/api/v1/health'" || true)"
  if [ "$code" = "200" ]; then ok=1; break; fi
  sleep 1
done
if [ "$ok" = 1 ]; then
  echo "回滚完成：Python 版在 8080 正常响应（health 200）。"
else
  echo "!! health 不是 200；看日志：journalctl -u $UNIT_NAME -n 80 --no-pager"
  exit 1
fi
