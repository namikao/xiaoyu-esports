#!/usr/bin/env bash
# 把 backend/ 部署到线上。密码走环境变量，不写死。
set -euo pipefail
HOST="${XY_HOST:-root@189.105.81.196}"
: "${XY_PASS:?先 export XY_PASS（见 .secrets.local.md）}"

cd "$(dirname "$0")/.."
python3 -c "import ast; ast.parse(open('backend/app.py').read())"
python3 -c "import ast; ast.parse(open('backend/lottery_api.py').read())"
python3 -c "import ast; ast.parse(open('backend/service_api.py').read())"

SSHPASS="$XY_PASS" sshpass -e scp \
  backend/app.py backend/lottery_api.py backend/service_api.py backend/module_apk.py \
  "$HOST:/opt/211-backend/"
SSHPASS="$XY_PASS" sshpass -e scp backend/static/admin.html "$HOST:/opt/211-backend/static/"

SSHPASS="$XY_PASS" sshpass -e ssh "$HOST" \
  'systemctl restart 211-backend && sleep 1 && systemctl is-active 211-backend && curl -s http://127.0.0.1:8080/api/v1/health'
