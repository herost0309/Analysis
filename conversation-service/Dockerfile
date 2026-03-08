# ============================================================
# Conversation Service - 独立部署 Dockerfile
# 对话服务：消息处理、AI Bot集成、人工转接决策
# ============================================================

FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

COPY pom.xml .
COPY common/pom.xml common/
COPY conversation-service/pom.xml conversation-service/

RUN mvn dependency:go-offline -B -pl conversation-service -am

COPY common/ common/
COPY conversation-service/ conversation-service/

RUN mvn clean package -pl conversation-service -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

RUN addgroup -S chatplatform && \
    adduser -S conversation-service -G chatplatform

WORKDIR /app

COPY --from=builder /build/conversation-service/target/*.jar app.jar

RUN mkdir -p /app/logs && chown -R conversation-service:chatplatform /app

USER conversation-service

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8083}/actuator/health || exit 1

EXPOSE 8083

# 对话服务需要足够内存处理 AI 响应
ENV JAVA_OPTS="-Xms512m -Xmx1g \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
