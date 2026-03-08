# ============================================================
# Agent Connector Service - 独立部署 Dockerfile
# 人工客服服务：Genesys连接、会话管理、消息桥接
# ============================================================

FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

COPY pom.xml .
COPY common/pom.xml common/
COPY agent-connector/pom.xml agent-connector/

RUN mvn dependency:go-offline -B -pl agent-connector -am

COPY common/ common/
COPY agent-connector/ agent-connector/

RUN mvn clean package -pl agent-connector -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

RUN addgroup -S chatplatform && \
    adduser -S agent-connector -G chatplatform

WORKDIR /app

COPY --from=builder /build/agent-connector/target/*.jar app.jar

RUN mkdir -p /app/logs && chown -R agent-connector:chatplatform /app

USER agent-connector

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8085}/actuator/health || exit 1

EXPOSE 8085

# Agent 服务需要维护长连接
ENV JAVA_OPTS="-Xms256m -Xmx512m \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
