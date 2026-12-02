# syntax=docker/dockerfile:1

# ---- build stage: full JDK + Maven wrapper, compiles and packages the jar ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
# Copy only the build descriptors first so dependency downloads are cached until pom.xml changes.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -ntp dependency:go-offline
COPY src src
# Tests run in CI (./mvnw verify) before an image is built; skipping them here keeps image builds fast.
RUN ./mvnw -B -ntp -DskipTests package && cp target/wallet-*.jar /workspace/app.jar

# ---- runtime stage: JRE only, non-root, small ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S wallet && adduser -S -G wallet -h /app wallet \
    && mkdir -p /app/data && chown -R wallet:wallet /app
WORKDIR /app
COPY --from=build --chown=wallet:wallet /workspace/app.jar /app/app.jar
USER wallet

# Container-aware heap sizing; exit (and let the platform restart us) rather than limp on after an OOM.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
# Used only if no database profile is set: file-based H2 inside the container.
ENV WALLET_DB_PATH=/app/data/wallet

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- "http://localhost:${PORT:-8080}/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
