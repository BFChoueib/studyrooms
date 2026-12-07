# ---------- build stage ----------
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Cache dependencies separately from source changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---------- runtime stage ----------
FROM eclipse-temurin:17-jre-alpine

# su-exec lets the container start as root (to fix volume ownership),
# then drop to an unprivileged user before running Java.
RUN apk add --no-cache su-exec \
    && addgroup -S studyrooms \
    && adduser -S studyrooms -G studyrooms

WORKDIR /app
COPY --from=build /workspace/target/studyrooms-backend-0.0.1-SNAPSHOT.jar app.jar

RUN mkdir -p /app/uploads && chown -R studyrooms:studyrooms /app

EXPOSE 8080

# Docker creates named volumes as root. Chown the upload folder once,
# then run the JVM as the non-root user.
ENTRYPOINT ["sh", "-c", "chown -R studyrooms:studyrooms /app/uploads && exec su-exec studyrooms java -jar /app/app.jar"]
