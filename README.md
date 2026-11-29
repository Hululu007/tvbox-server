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
java -jar target/tvbox-server-0.2.0.jar                     # 默认 8080
java -jar target/tvbox-server-0.2.0.jar --server.port=8081  # 换端口
```

电视/手机上访问时，把 App 设置页的「服务器地址」填成 `http://<电脑IP>:8080`。

## 目录约定

```
data/config.json        # 下发的 TVBox 配置（进仓库）
data/app-latest.apk     # 待发布的 APK（已 gitignore，不进仓库）
```

## 技术栈说明

Spring Boot 4 / Spring Framework 7，全 `jakarta.*` 命名空间，Jackson 3 负责 JSON 序列化
（`VersionResponse` 是 record，由 Jackson 3 直接输出）。
`/api/config` 刻意返回原始字符串，避免大配置被二次序列化改动内容。
