FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system clinic \
    && useradd --system --gid clinic --uid 10001 --home-dir /app clinic \
    && mkdir -p /app \
    && chown clinic:clinic /app

WORKDIR /app
COPY --from=build --chown=clinic:clinic /workspace/target/clinic-1.0.0.jar /app/app.jar

USER clinic
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java -Xms128m -Xmx512m -XX:+ExitOnOutOfMemoryError ${JAVA_EXTRA_OPTS:-} -jar /app/app.jar"]

