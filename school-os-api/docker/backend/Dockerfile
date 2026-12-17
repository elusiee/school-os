FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

COPY gradlew build.gradle.kts settings.gradle.kts ./
COPY gradle ./gradle
RUN chmod +x ./gradlew
COPY src ./src
RUN ./gradlew --no-daemon bootJar -x test
RUN set -eux; \
    app_jar="$(find build/libs -maxdepth 1 -type f -name '*.jar' ! -name '*-plain.jar' | head -n 1)"; \
    test -n "$app_jar"; \
    cp "$app_jar" /workspace/app.jar

# trivy:ignore:DS-0026 No curl/wget in jre image; deploy.sh checks actuator from host
FROM eclipse-temurin:25-jre
WORKDIR /app

# Apply OS security updates (base image packages).
RUN apt-get update \
    && apt-get upgrade -y --no-install-recommends \
    && rm -rf /var/lib/apt/lists/*

# UID 65532 matches the volume's current ownership.
# If you prefer 10001, change this AND re-chown the volume on the host.
RUN useradd --system --uid 65532 --create-home appuser \
    && mkdir -p /app/storage \
    && chown -R appuser:appuser /app

COPY --from=build --chown=appuser:appuser /workspace/app.jar /app/app.jar

USER appuser

# trivy:ignore:DS-0026 eclipse-temurin:25-jre has no curl/wget; deploy.sh checks actuator from host
EXPOSE 8080
EXPOSE 9090

ENTRYPOINT ["java", \
    "-XX:MaxRAMPercentage=75.0", \
    "-XX:+ExitOnOutOfMemoryError", \
    "-jar", "/app/app.jar"]

# No HEALTHCHECK: eclipse-temurin:25-jre doesn't ship wget/curl.
# deploy.sh gates deployment via `curl http://127.0.0.1:9090/actuator/health`
# from the host, which is the source of truth.