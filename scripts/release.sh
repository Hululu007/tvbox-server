#!/usr/bin/env bash
set -euo pipefail

# 命令行发布一个 APK（等价于 /admin 页面上的上传）
# 用法： ./scripts/release.sh <apk路径> <versionCode> <versionName> [更新说明]
# 环境变量：
#   SERVER  默认取 .env 的 TVBOX_PUBLIC_BASE_URL，再退回 https://tvbox.mikeyxu.top
#   SECRET  上传密钥，默认取 .env 的 TVBOX_UPLOAD_SECRET（必填，不再有内置默认口令）
cd "$(dirname "$0")/.."

if [ -f .env ]; then
  set -a
  # shellcheck disable=SC1091
  . ./.env
  set +a
fi

APK="${1:?用法: scripts/release.sh <apk> <versionCode> <versionName> [changelog]}"
CODE="${2:?缺少 versionCode}"
NAME="${3:?缺少 versionName}"
NOTE="${4:-}"
SERVER="${SERVER:-${TVBOX_PUBLIC_BASE_URL:-https://tvbox.mikeyxu.top}}"
SECRET="${SECRET:-${TVBOX_UPLOAD_SECRET:-}}"

if [ -z "$SECRET" ]; then
  echo "缺少上传密钥：export SECRET=... 或在仓库根目录的 .env 里设置 TVBOX_UPLOAD_SECRET" >&2
  exit 1
fi

echo "上传 $APK 到 $SERVER （versionCode=$CODE versionName=$NAME）"
curl -fsS -X POST "$SERVER/api/admin/upload" \
  -H "X-Upload-Secret: $SECRET" \
  -F "file=@$APK" \
  -F "versionCode=$CODE" \
  -F "versionName=$NAME" \
  -F "changelog=$NOTE" \
  -F "force=false"
echo
curl -fsS "$SERVER/api/version"
echo
