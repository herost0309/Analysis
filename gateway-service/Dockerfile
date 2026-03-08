# ============================================================
# Gateway Service - 独立部署 Dockerfile
# 网关服务：WebSocket连接管理、消息路由、认证校验
# ============================================================

FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

COPY pom.xml .
COPY common/pom.xml common/
COPY gateway-service/pom.xml gateway-service/

RUN mvn dependency:go-offline -B -pl gateway-service -am

COPY common/ common/
COPY gateway-service/ gateway-service/

RUN mvn clean package -pl gateway-service -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

RUN addgroup -S chatplatform && \
    adduser -S gateway-service -G chatplatform

WORKDIR /app

COPY --from=builder /build/gateway-service/target/*.jar app.jar

RUN mkdir -p /app/logs && chown -R gateway-service:chatplatform /app

USER gateway-service

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8080}/actuator/health || exit 1

EXPOSE 8080

# 网关服务需要更多内存处理 WebSocket 连接
ENV JAVA_OPTS="-Xms512m -Xmx1g \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -XX:+UseStringDeduplication \
    -XX:MaxDirectMemorySize=256m \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
