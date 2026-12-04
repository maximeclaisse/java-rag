# syntax=docker/dockerfile:1

# ---- Build: compile and produce the executable jar -------------------------
# Tests run in CI (`./gradlew build`), not in the image build, to keep it fast.
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY . .
# The Gradle cache is a BuildKit cache mount: dependencies are not re-downloaded on every
# build, and the cache never ends up in an image layer.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew bootJar --no-daemon

# ---- Runtime: JRE only, unprivileged user ----------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring \
    && mkdir -p /data/uploads && chown -R spring:spring /data
USER spring
COPY --from=build --chown=spring:spring /workspace/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
