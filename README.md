# tvbox-server

TVBox TV 自用后端：**版本推送 / 配置下发 / APK 托管**，三个端点，Spring Boot 4 + Java 21。

## 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/version` | 返回 versionCode / versionName / apkUrl / changelog / forceUpdate，apkUrl 是绝对地址 |
| GET | `/api/config` | 原样下发 `data/config.json`（一份 TVBox 配置 JSON） |
| GET | `/downloads/app-latest.apk` | 托管 `data/app-latest.apk` |

## 推新版本

1. 改 `src/main/resources/application.yml`：

```yaml
tvbox:
  version:
    code: 3          # 必须大于 App 当前的 versionCode
    name: "0.3.0"
    changelog: "本次更新内容"
    force: false
```

2. 把新 APK 覆盖到 `data/app-latest.apk`
3. 重启服务

App 端启动时请求 `/api/version`，versionCode 更大就弹更新框，下载后通过 FileProvider 交给系统安装器。

## 本地运行

```bash
mvn -DskipTests package
java -jar target/tvbox-server-0.2.0.jar                     # 默认 8002
java -jar target/tvbox-server-0.2.0.jar --server.port=8081  # 换端口
```

电视/手机上访问时，把 App 设置页的「服务器地址」填成 `http://<电脑IP>:8002`。

## Docker Compose 部署

```bash
# 首次：构建镜像并后台启动（第一次会下 Maven 依赖，约 3~5 分钟）
docker compose up -d --build

docker compose ps          # 状态（带 healthcheck，正常显示 healthy）
docker compose logs -f     # 跟踪日志
docker compose down        # 停止并移除容器
```

要点：

- **端口**：`docker-compose.yml` 里写的是 `"8002:8002"`，左边是宿主机端口；想用 8081 就改成 `"8002:8002"`。
- **数据目录**：`./data` 挂载到容器 `/app/data`，换配置 / 换 APK 只改宿主机文件，不用重建镜像。
- **版本号优先级**：`docker-compose.yml` 的 `environment` 会**覆盖** `application.yml` 里的 `tvbox.version.*`
  （Spring Boot relaxed binding：`TVBOX_VERSION_CODE` 对应 `tvbox.version.code`），两边都改时以环境变量为准。
- **不重建镜像也能换版本**：改 compose 里的 `TVBOX_VERSION_CODE` 后 `docker compose up -d` 即可；
  只有改了 Java 代码才需要加 `--build`。
- **健康检查**：不装 curl（省一次 apt），`HEALTHCHECK` 用 bash 的 `/dev/tcp` 探测 8002 端口，`docker compose ps` 能看到 healthy / unhealthy。
- **构建加速**：构建阶段读取 `docker/maven-settings.xml` 走阿里云 Maven 镜像，国内网络首次构建从十几分钟降到 3~5 分钟。

### 用 Docker 推一个新版本

```bash
cp /path/to/new-app.apk data/app-latest.apk   # 1. 换包
vi docker-compose.yml                         # 2. 把 TVBOX_VERSION_CODE 改成更大的数
docker compose up -d                          # 3. 生效（几秒）
```

App 端下次启动就会看到更新提示。

### 不用 compose 直接跑

```bash
cd /path/to/tvbox-server
docker build -t tvbox-server:0.2.0 .
docker run -d --name tvbox-server -p 8002:8002 \
  -v "$(pwd)/data:/app/data" \
  -e TVBOX_VERSION_CODE=2 tvbox-server:0.2.0
```

## 目录约定

```
data/config.json        # 下发的 TVBox 配置（进仓库）
data/app-latest.apk     # 待发布的 APK（已 gitignore，不进仓库）
```

## 技术栈说明

Spring Boot 4 / Spring Framework 7，全 `jakarta.*` 命名空间，Jackson 3 负责 JSON 序列化
（`VersionResponse` 是 record，由 Jackson 3 直接输出）。
`/api/config` 刻意返回原始字符串，避免大配置被二次序列化改动内容。
