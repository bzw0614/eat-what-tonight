FROM eclipse-temurin:17-jre

# 设置时区
ENV TZ=Asia/Shanghai

# JVM 内存配置
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

# 安装必要软件
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl tzdata \
    && rm -rf /var/lib/apt/lists/*

# 设置工作目录
WORKDIR /app

# 复制 Java 应用
COPY app.jar /app/app.jar

# 声明端口
EXPOSE 8080

# 健康检查
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8080/api/v1/health || exit 1

# 启动应用
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
