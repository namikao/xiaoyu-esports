#!/usr/bin/env bash
# 把线上 211-backend（FastAPI/uvicorn）切换到 Go 二进制 xiaoyu-backend。
#
# 只动 8080 后端；8081 控制台保持 Python 版运行（见 README.md 检查表）。
# 任何一步校验失败都会自动恢复切换前的 systemd unit（含 uvicorn 的那份备份）。
#
# 用法：
#   export XY_PASS='...'            # 服务器 root 密码，见本地 .secrets.local.md
#   export SERVICE_KEY='...'        # 必须与 /opt/xiaoyu-console/.env 一致
#   export ADMIN_PASSWORD='...'     # 与线上 211-backend 当前一致
#   bash backend-go/deploy/switch-to-go.sh
#
# 可选覆盖：
#   XY_HOST=root@其他IP  RUN_ID=<GitHub run id>  ARTIFACT_NAME=backend-bin
set -euo pipefail
umask 077

REPO="namikao/xiaoyu-esports"
HOST="${XY_HOST:-root@189.105.81.196}"
APP_DIR="/opt/211-backend"
BIN="$APP_DIR/xiaoyu-backend"
UNIT_NAME="211-backend"
UNIT="/etc/systemd/system/$UNIT_NAME.service"
DB="$APP_DIR/data/211.db"
API="http://127.0.0.1:8080"
DATE="$(date +%Y%m%d-%H%M%S)"

: "${XY_PASS:?先 export XY_PASS（见 .secrets.local.md）}"
: "${SERVICE_KEY:?先 export SERVICE_KEY（必须与 /opt/xiaoyu-console/.env 里的 SERVICE_KEY 一致）}"
: "${ADMIN_PASSWORD:?先 export ADMIN_PASSWORD（与线上 systemd 里的一致）}"

# SERVICE_KEY 必须是真值：曾经把 `$(sshpass -e ssh ...)` 的 usage 输出当成密钥写进 unit，
# 结果 8080 与 8081 的 key 对不上，控制台所有 /api/admin/* 反代都 401（表现为「登录后又未登录」）。
case "$SERVICE_KEY" in
  *[[:space:]]*) echo "SERVICE_KEY 含空白字符，像是把命令输出当成了密钥：$SERVICE_KEY" >&2; exit 1 ;;
esac
[ "${#SERVICE_KEY}" -ge 16 ] || { echo "SERVICE_KEY 太短（${#SERVICE_KEY} 位），检查取值命令" >&2; exit 1; }

for c in gh ssh sshpass scp python3 sha256sum od; do
  command -v "$c" >/dev/null || { echo "缺少命令: $c"; exit 1; }
done
gh auth status >/dev/null 2>&1 || { echo "gh 未登录：先 gh auth login"; exit 1; }

export SSHPASS="$XY_PASS"
ssh_() { sshpass -e ssh -o StrictHostKeyChecking=accept-new "$HOST" "$@"; }
scp_() { sshpass -e scp -o StrictHostKeyChecking=accept-new "$@"; }

mkdir -p /tmp/opencode
TMP="$(mktemp -d /tmp/opencode/switch-go.XXXXXX)"
trap 'rm -rf "$TMP"' EXIT

# 校验失败时调用：恢复含 uvicorn 的最新 unit 备份，然后退出 1。
rollback_now() {
  local rc=0 bak=""
  set +e
  echo "!! 校验失败，自动回滚到 Python 版（8080 会短暂重启）"
  bak="$(ssh_ "ls -1t '$UNIT'.bak-go-* 2>/dev/null | xargs -r grep -l uvicorn | head -1")"
  if [ -n "$bak" ]; then
    echo "   恢复 unit: $bak"
    ssh_ "cp -p '$bak' '$UNIT' && systemctl daemon-reload && systemctl restart '$UNIT_NAME'"
    rc=$?
  else
    echo "!! 找不到含 uvicorn 的 unit 备份，无法自动回滚；请手动跑 rollback-to-python.sh"
    rc=1
  fi
  if [ "$rc" = 0 ]; then
    sleep 2
    ssh_ "systemctl is-active --quiet '$UNIT_NAME' && curl -fsS --max-time 5 -o /dev/null '$API/api/v1/health'" || rc=1
  fi
  set -e
  if [ "$rc" = 0 ]; then
    echo "   回滚完成，health 正常"
  else
    echo "!! 自动回滚未完成，人工检查：journalctl -u $UNIT_NAME -n 80 --no-pager"
  fi
  exit 1
}

echo "== 0/6 预检"
ssh_ "test -f '$UNIT' && test -f '$APP_DIR/app.py'" || { echo "服务器上找不到 unit 或 app.py"; exit 1; }
ssh_ "systemctl is-active --quiet '$UNIT_NAME'" || { echo "211-backend 当前不是 active，先确认线上状态"; exit 1; }
ssh_ "curl -fsS --max-time 5 -o /dev/null '$API/api/v1/health'" || { echo "切换前 health 不通，先别切"; exit 1; }
ssh_ "test -x '$APP_DIR/.venv/bin/uvicorn'" || echo "提示：未找到 $APP_DIR/.venv/bin/uvicorn（回滚时用备份 unit，一般不影响）"

echo "== 1/6 下载最新成功的 CI 产物"
RUN_ID="${RUN_ID:-$(gh run list -R "$REPO" -w backend-go --branch main --status success --limit 1 --json databaseId --jq '.[0].databaseId')}"
[ -n "${RUN_ID:-}" ] || { echo "找不到 workflow「backend-go」在 main 上的成功运行"; exit 1; }
ARTIFACT="${ARTIFACT_NAME:-backend-bin}"
# CI 目前把产物命名为 xiaoyu-backend-<sha>；先按约定名下载，失败就从该 run 的产物里自动找。
if ! gh run download "$RUN_ID" -R "$REPO" -n "$ARTIFACT" -D "$TMP/bin" >/dev/null 2>&1; then
  ARTIFACT="$(gh run view "$RUN_ID" -R "$REPO" --json artifacts --jq '.artifacts[].name' | grep -m1 'xiaoyu-backend' || true)"
  if [ -z "$ARTIFACT" ]; then
    echo "run $RUN_ID 里没有 xiaoyu-backend 产物，实际产物："
    gh run view "$RUN_ID" -R "$REPO" --json artifacts --jq '.artifacts[].name'
    exit 1
  fi
  echo "   产物名 $ARTIFACT 不存在，改用 $ARTIFACT"
  gh run download "$RUN_ID" -R "$REPO" -n "$ARTIFACT" -D "$TMP/bin" >/dev/null
fi
LOCAL_BIN="$(find "$TMP/bin" -type f -name xiaoyu-backend -print -quit)"
[ -n "$LOCAL_BIN" ] || { echo "产物里没有 xiaoyu-backend 文件"; exit 1; }
[ "$(head -c 4 "$LOCAL_BIN" | od -An -tx1 | tr -d ' \n')" = "7f454c46" ] || { echo "不是 ELF 二进制（产物可能被压坏）"; exit 1; }
chmod 755 "$LOCAL_BIN"
echo "   run=$RUN_ID artifact=$ARTIFACT"
sha256sum "$LOCAL_BIN"

echo "== 2/6 备份 app.py / DB / systemd unit"
ssh_ bash -s -- "$DATE" "$APP_DIR" "$UNIT" "$DB" <<'REMOTE'
set -euo pipefail
DATE="$1"; APP_DIR="$2"; UNIT="$3"; DB="$4"
cp -p "$APP_DIR/app.py" "$APP_DIR/app.py.bak-go-$DATE"
echo "   app.py 备份: $APP_DIR/app.py.bak-go-$DATE"
# 只在第一次切换时备份 unit；重复执行时不要用 Go unit 覆盖掉 Python 备份。
if grep -q 'xiaoyu-backend' "$UNIT"; then
  echo "   unit 已指向 Go 二进制，跳过 unit 备份（保留已有的 .bak-go-*）"
else
  cp -p "$UNIT" "$UNIT.bak-go-$DATE"
  echo "   unit 备份: $UNIT.bak-go-$DATE"
fi
if [ -e "/root/211-go-switch-$DATE.db" ]; then
  echo "   DB 备份已存在: /root/211-go-switch-$DATE.db"
else
  # 用 sqlite 在线备份，服务运行中也能拿到一致快照。
  python3 - "$DB" "/root/211-go-switch-$DATE.db" <<'PY'
import sqlite3, sys
src = sqlite3.connect(f"file:{sys.argv[1]}?mode=ro", uri=True)
dst = sqlite3.connect(sys.argv[2])
with dst:
    src.backup(dst)
dst.close()
src.close()
PY
  echo "   DB 备份: /root/211-go-switch-$DATE.db"
fi
REMOTE

echo "== 3/6 生成 Go 版 unit"
ssh_ "cat '$UNIT'" > "$TMP/unit.orig"
python3 - "$TMP/unit.orig" "$TMP/unit.new" "$APP_DIR" <<'PY'
import os, re, sys
src, dst, app_dir = sys.argv[1:4]
lines = open(src, encoding="utf-8").read().splitlines()


def env_line(key, value):
    # systemd: % 要写成 %% 才不会被当 specifier；含特殊字符时加双引号并转义。
    value = value.replace("%", "%%")
    if re.fullmatch(r"[A-Za-z0-9_.@+,:/-]*", value):
        return f"Environment={key}={value}"
    value = value.replace("\\", "\\\\").replace('"', '\\"')
    return f'Environment="{key}={value}"'


out, seen = [], {"exec": False, "wd": False, "admin": False, "db": False, "key": False}
for line in lines:
    s = line.strip()
    if s.startswith("ExecStart="):
        if not seen["exec"]:
            out.append(f"ExecStart={app_dir}/xiaoyu-backend")
            seen["exec"] = True
        continue
    if s.startswith("WorkingDirectory="):
        seen["wd"] = True
        out.append(f"WorkingDirectory={app_dir}")
        continue
    if s.startswith("Environment="):
        body = s[len("Environment="):].strip().strip('"')
        key = body.split("=", 1)[0]
        if key == "SERVICE_KEY":
            seen["key"] = True
            out.append(env_line("SERVICE_KEY", os.environ["SERVICE_KEY"]))
            continue
        if key == "ADMIN_PASSWORD":
            seen["admin"] = True
        if key == "DB_PATH":
            seen["db"] = True
        out.append(line)
        continue
    out.append(line)

extras = []
if not seen["exec"]:
    extras.append(f"ExecStart={app_dir}/xiaoyu-backend")
if not seen["wd"]:
    extras.append(f"WorkingDirectory={app_dir}")
if not seen["key"]:
    extras.append(env_line("SERVICE_KEY", os.environ["SERVICE_KEY"]))
if not seen["admin"]:
    extras.append(env_line("ADMIN_PASSWORD", os.environ["ADMIN_PASSWORD"]))
if not seen["db"]:
    extras.append(f"Environment=DB_PATH={app_dir}/data/211.db")

# Environment=/WorkingDirectory= 只能放在 [Service] 段内，不能追加到 [Install] 后面。
start = next((i for i, l in enumerate(out) if l.strip() == "[Service]"), None)
if start is None:
    sys.exit("unit 里没有 [Service] 段，拒绝修改")
end = next((i for i in range(start + 1, len(out)) if out[i].strip().startswith("[")), len(out))
out[end:end] = extras
open(dst, "w", encoding="utf-8").write("\n".join(out) + "\n")
PY
grep -q "^ExecStart=$APP_DIR/xiaoyu-backend$" "$TMP/unit.new" || { echo "生成的 unit 未指向 Go 二进制"; exit 1; }

echo "== 4/6 上传二进制与 unit"
# 先传 xiaoyu-backend.new 再 mv：重复执行时避免覆盖正在运行的二进制报 Text file busy。
scp_ "$LOCAL_BIN" "$HOST:$BIN.new"
scp_ "$TMP/unit.new" "$HOST:$UNIT"
ssh_ "chmod 755 '$BIN.new' && mv -f '$BIN.new' '$BIN' && chmod 644 '$UNIT'"

echo "== 5/6 daemon-reload + restart"
ssh_ "systemctl daemon-reload && systemctl restart '$UNIT_NAME'"
active=0
for _ in $(seq 1 15); do
  if ssh_ "systemctl is-active --quiet '$UNIT_NAME'"; then active=1; break; fi
  sleep 1
done
[ "$active" = 1 ] || { ssh_ "journalctl -u '$UNIT_NAME' -n 30 --no-pager" || true; rollback_now; }

echo "== 6/6 接口校验"
check() {
  local path="$1" code=""
  for _ in $(seq 1 10); do
    code="$(ssh_ "curl -s --max-time 5 -o /dev/null -w '%{http_code}' '$API$path'" || true)"
    [ "$code" = "200" ] && { echo "   200 $path"; return 0; }
    sleep 1
  done
  echo "   FAIL $path -> ${code:-无响应}"
  return 1
}
check /api/v1/health || { ssh_ "journalctl -u '$UNIT_NAME' -n 30 --no-pager" || true; rollback_now; }
check /api/v1/config || rollback_now
check /api/v1/announcements || rollback_now
check /api/v1/version || rollback_now
# 确认主进程真的是新二进制，而不是还在跑 uvicorn。
ssh_ 'test "$(readlink -f /proc/$(systemctl show -p MainPID --value 211-backend)/exe)" = "/opt/211-backend/xiaoyu-backend"' \
  || { echo "   主进程不是 xiaoyu-backend"; rollback_now; }

echo
echo "切换完成。"
echo "  二进制: $BIN（run=$RUN_ID，sha256 见上）"
echo "  unit:   $UNIT（Python 版备份保留在 $UNIT.bak-go-*）"
echo "  回滚:   export XY_PASS=...; bash backend-go/deploy/rollback-to-python.sh"
echo "  注意:   8081 控制台仍是 Python 版；SERVICE_KEY 必须与 /opt/xiaoyu-console/.env 一致。"
