#!/usr/bin/env bash
set -euo pipefail

# 参考 album-server 的部署脚本：起容器并等健康检查通过
cd "$(dirname "$0")/.."

# 上传密钥是必填项（compose 里是 ${VAR:?}），第一次部署先引导建 .env
if [ ! -f .env ]; then
  cp .env.example .env
  echo "已生成 .env，请先填好 TVBOX_UPLOAD_SECRET 再重新执行：" >&2
  echo "  vi .env        # TVBOX_UPLOAD_SECRET=$(openssl rand -hex 16)" >&2
  exit 1
fi
set -a
# shellcheck disable=SC1091
. ./.env
set +a
if [ -z "${TVBOX_UPLOAD_SECRET:-}" ]; then
  echo ".env 里 TVBOX_UPLOAD_SECRET 为空：管理接口会被整体禁用。先填一个随机密钥（openssl rand -hex 16）" >&2
  exit 1
fi

mkdir -p data/releases
chmod 755 data data/releases 2>/dev/null || true

docker compose up -d --build

PUBLIC="${TVBOX_PUBLIC_BASE_URL:-https://tvbox.mikeyxu.top}"

echo "等待服务就绪（容器内 8002）..."
for i in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:8002/api/version >/dev/null 2>&1; then
    echo "容器内已就绪："
    curl -fsS http://127.0.0.1:8002/api/version
    echo
    echo "对外地址 ${PUBLIC}/api/version ："
    if curl -fsS --max-time 10 "${PUBLIC}/api/version"; then
      echo
    else
      echo "（外网地址暂时不可达：检查反代是否已配置、证书状态、DNS 与端口放行）" >&2
    fi
    docker compose ps
    exit 0
  fi
  sleep 2
done

echo "服务启动超时，请查看：docker compose logs --tail=200 tvbox-server" >&2
exit 1
