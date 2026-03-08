# ============================================================
# Auth Service - 独立部署 Dockerfile
# 认证服务：JWT Token 签发、验证、刷新
# ============================================================

# ============== 构建阶段 ==============
FROM maven:3.9-eclipse-temurin-17-alpine AS builder

WORKDIR /build

# 复制父 POM 和 common 模块
COPY pom.xml .
COPY common/pom.xml common/
COPY auth-service/pom.xml auth-service/

# 下载依赖（利用 Docker 缓存）
RUN mvn dependency:go-offline -B -pl auth-service -am

# 复制源代码
COPY common/ common/
COPY auth-service/ auth-service/

# 构建
RUN mvn clean package -pl auth-service -am -DskipTests -B

# ============== 运行阶段 ==============
FROM eclipse-temurin:17-jre-alpine

# 安装必要工具
RUN apk add --no-cache curl tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

# 创建非 root 用户
RUN addgroup -S chatplatform && \
    adduser -S auth-service -G chatplatform

WORKDIR /app

# 复制构建产物
COPY --from=builder /build/auth-service/target/*.jar app.jar

# 创建日志目录
RUN mkdir -p /app/logs && chown -R auth-service:chatplatform /app

USER auth-service

# 健康检查
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:${SERVER_PORT:-8081}/actuator/health || exit 1

# 暴露端口
EXPOSE 8081

# JVM 优化参数
ENV JAVA_OPTS="-Xms256m -Xmx512m \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -XX:+UseStringDeduplication \
    -Djava.security.egd=file:/dev/./urandom"

# 启动命令
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
