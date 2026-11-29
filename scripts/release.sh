#!/usr/bin/env bash
set -euo pipefail

# 命令行发布一个 APK（等价于 /admin 页面上的上传）
# 用法： ./scripts/release.sh <apk路径> <versionCode> <versionName> [更新说明]
# 环境变量：
#   SERVER  默认 http://127.0.0.1:8002
#   SECRET  上传密钥，默认 change-me-in-production
APK="${1:?用法: scripts/release.sh <apk> <versionCode> <versionName> [changelog]}"
CODE="${2:?缺少 versionCode}"
NAME="${3:?缺少 versionName}"
NOTE="${4:-}"
SERVER="${SERVER:-http://127.0.0.1:8002}"
SECRET="${SECRET:-change-me-in-production}"

echo "上传 $APK 到 $SERVER （versionCode=$CODE versionName=$NAME）"
curl -fsS -X POST "$SERVER/api/admin/upload"   -H "X-Upload-Secret: $SECRET"   -F "file=@$APK"   -F "versionCode=$CODE"   -F "versionName=$NAME"   -F "changelog=$NOTE"   -F "force=false"
echo
curl -fsS "$SERVER/api/version"
echo
