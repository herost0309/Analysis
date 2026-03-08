# ============================================================
# Config Service - 独立部署 Dockerfile
# 配置服务：用户偏好、租户配置、区域配置、功能开关
# ============================================================

FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

COPY pom.xml .
COPY common/pom.xml common/
COPY config-service/pom.xml config-service/

RUN mvn dependency:go-offline -B -pl config-service -am

COPY common/ common/
COPY config-service/ config-service/

RUN mvn clean package -pl config-service -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

RUN addgroup -S chatplatform && \
    adduser -S config-service -G chatplatform

WORKDIR /app

COPY --from=builder /build/config-service/target/*.jar app.jar

RUN mkdir -p /app/logs && chown -R config-service:chatplatform /app

USER config-service

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8082}/actuator/health || exit 1

EXPOSE 8082

ENV JAVA_OPTS="-Xms256m -Xmx512m \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
