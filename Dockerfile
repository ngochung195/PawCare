# Stage 1: Build Spring Boot executable JAR with Maven & Java 17
FROM maven:3.9.9-eclipse-temurin-17-alpine AS build
WORKDIR /app

# Cache Maven dependencies first
COPY pom.xml ./
RUN mvn dependency:go-offline -B

# Copy source and build application JAR
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Lightweight Java 17 JRE runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Create non-root user and upload directories (public + private care photos)
RUN addgroup -S pawcare && adduser -S pawcare -G pawcare \
    && mkdir -p /app/uploads /app/uploads-private \
    && chown -R pawcare:pawcare /app

COPY --from=build --chown=pawcare:pawcare /app/target/pawcare-*.jar /app/app.jar

USER pawcare

ENV PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    STORAGE_PROVIDER=LOCAL \
    UPLOAD_DIR=/app/uploads \
    PRIVATE_UPLOAD_DIR=/app/uploads-private \
    TZ=Asia/Ho_Chi_Minh

EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-Duser.timezone=Asia/Ho_Chi_Minh", "-jar", "/app/app.jar"]
