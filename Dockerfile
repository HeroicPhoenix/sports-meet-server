# 构建上下文：sports-meet-server 仓库根目录
# =========================
# Build stage
# =========================
FROM crpi-v2fmzydhnzmlpzjc.cn-shanghai.personal.cr.aliyuncs.com/machenkai/maven:3.9.9-eclipse-temurin-21 AS builder

WORKDIR /app

# 在构建镜像内直接写入阿里云 Maven 镜像配置，无需项目中的 docker/settings.xml。
RUN set -eux; \
    mkdir -p /root/.m2; \
    printf '%s\n' \
    '<settings xmlns="http://maven.apache.org/SETTINGS/1.2.0"' \
    '          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"' \
    '          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.2.0 https://maven.apache.org/xsd/settings-1.2.0.xsd">' \
    '  <mirrors>' \
    '    <mirror>' \
    '      <id>aliyun-public</id>' \
    '      <mirrorOf>*</mirrorOf>' \
    '      <name>Aliyun Public Mirror</name>' \
    '      <url>https://maven.aliyun.com/repository/public</url>' \
    '    </mirror>' \
    '  </mirrors>' \
    '</settings>' \
    > /root/.m2/settings.xml

# 先复制 pom 并预下载依赖，充分利用 Docker 构建缓存。
COPY pom.xml LICENSE NOTICE THIRD_PARTY_NOTICES.md /app/
RUN mvn -q -B -s /root/.m2/settings.xml dependency:go-offline -DskipTests

# 复制源码和资源；集成测试依赖外部 MySQL/Redis，在独立验收环境执行。
COPY src /app/src
RUN mvn -q -B -s /root/.m2/settings.xml clean package -DskipTests

# =========================
# Runtime stage
# =========================
FROM crpi-v2fmzydhnzmlpzjc.cn-shanghai.personal.cr.aliyuncs.com/machenkai/eclipse-temurin:21-jre

WORKDIR /opt/sports-meet-server

ENV TZ=Asia/Shanghai
ENV JAVA_OPTS="-Xms256m -Xmx768m"
# 服务端口由 PORT 环境变量控制。
ENV PORT=8080

COPY --from=builder /app/target/sports-meet-server.jar /opt/sports-meet-server/app.jar
COPY LICENSE NOTICE THIRD_PARTY_NOTICES.md /usr/share/licenses/sports-meet-server/

LABEL org.opencontainers.image.title="sports-meet-server" \
      org.opencontainers.image.description="胡闹运动会 Spring Boot WebSocket backend" \
      org.opencontainers.image.version="1.0.0" \
      org.opencontainers.image.licenses="Apache-2.0" \
      org.opencontainers.image.authors="Sports Meet Contributors"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /opt/sports-meet-server/app.jar"]
