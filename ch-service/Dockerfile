# ============================================================
# CH Service (Channel History) - 独立部署 Dockerfile
# 聊天历史服务：消息持久化、敏感数据加密、数据仓库同步
# ============================================================

FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

COPY pom.xml .
COPY common/pom.xml common/
COPY ch-service/pom.xml ch-service/

RUN mvn dependency:go-offline -B -pl ch-service -am

COPY common/ common/
COPY ch-service/ ch-service/

RUN mvn clean package -pl ch-service -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

RUN addgroup -S chatplatform && \
    adduser -S ch-service -G chatplatform

WORKDIR /app

COPY --from=builder /build/ch-service/target/*.jar app.jar

RUN mkdir -p /app/logs && chown -R ch-service:chatplatform /app

USER ch-service

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8084}/actuator/health || exit 1

EXPOSE 8084

# CH 服务需要处理数据加密和同步
ENV JAVA_OPTS="-Xms256m -Xmx512m \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
