# Stage 1: Build artifact
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

# Tải dependency trước để tận dụng layer cache
COPY build.gradle settings.gradle gradlew ./
COPY gradle ./gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src ./src
RUN ./gradlew bootJar --no-daemon

# Stage 2: Runtime image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Vá các package hệ điều hành đã có bản sửa lỗi
RUN apk upgrade --no-cache \
    && addgroup -S -g 10001 app \
    && adduser -S -u 10001 -G app app

COPY --from=builder /workspace/build/libs/*.jar app.jar

USER app

EXPOSE 9000
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
