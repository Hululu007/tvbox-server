# syntax=docker/dockerfile:1.7
# ---------- 构建阶段：用 Maven 打 fat jar ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

# 国内网络下直连 Maven Central 很慢，这里换成阿里云镜像（放 /root/.m2 会被 Maven 自动读取）
COPY docker/maven-settings.xml /root/.m2/settings.xml

# 说明：这里没用 dependency:go-offline —— 它会把所有 profile/插件的依赖全下一遍，
# 实测在国内网络下会卡好几分钟。直接 package 只解析真正需要的依赖，配合上面的阿里云镜像够快。
COPY pom.xml .
COPY src ./src
# 用 BuildKit 的 cache mount 缓存 ~/.m2：第二次构建不用重新下载依赖（服务器带宽紧张时非常关键）
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

# ---------- 运行阶段：只要 JRE ----------
FROM eclipse-temurin:21-jre

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Dfile.encoding=UTF-8"

WORKDIR /app
COPY --from=build /src/target/*.jar /app/app.jar
RUN mkdir -p /app/data

EXPOSE 8002
VOLUME ["/app/data"]

# 不装 curl（apt 在国内也慢），直接用 bash 的 /dev/tcp 探测端口
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8002"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
