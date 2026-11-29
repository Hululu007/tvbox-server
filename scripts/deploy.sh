#!/usr/bin/env bash
set -euo pipefail

# 参考 album-server 的部署脚本：起容器并等健康检查通过
cd "$(dirname "$0")/.."

mkdir -p data/releases
chmod 755 data data/releases 2>/dev/null || true

docker compose up -d --build

echo "等待服务就绪..."
for i in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:8002/api/version >/dev/null 2>&1; then
    echo "服务已就绪："
    curl -fsS http://127.0.0.1:8002/api/version
    echo
    docker compose ps
    exit 0
  fi
  sleep 2
done

echo "服务启动超时，请查看：docker compose logs --tail=200 tvbox-server" >&2
exit 1
