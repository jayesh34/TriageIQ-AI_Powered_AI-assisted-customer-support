# syntax=docker/dockerfile:1.7
FROM maven:3.9.16-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2/repository \
    set -eu; \
    attempt=1; \
    while [ "$attempt" -le 3 ]; do \
        if mvn -B -ntp -U -DskipTests package; then \
            exit 0; \
        fi; \
        if [ "$attempt" -eq 3 ]; then \
            exit 1; \
        fi; \
        find /root/.m2/repository -type f \( -name '*.lastUpdated' -o -name '*.part*' \) -delete; \
        sleep "$((attempt * 5))"; \
        attempt=$((attempt + 1)); \
    done

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 appuser
COPY --from=build --chown=10001:0 /workspace/target/triageiq-*.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
