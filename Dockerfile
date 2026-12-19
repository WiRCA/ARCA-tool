# syntax=docker/dockerfile:1

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY frontend frontend
COPY src src
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar
# Separate layers, so that a new version of the application does not repeat its libraries
RUN cp build/libs/*.jar arca.jar && java -Djarmode=tools -jar arca.jar extract --layers --destination layers

FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S arca && adduser -S -G arca arca
WORKDIR /app
COPY --from=build /workspace/layers/dependencies/ ./
COPY --from=build /workspace/layers/spring-boot-loader/ ./
COPY --from=build /workspace/layers/snapshot-dependencies/ ./
COPY --from=build /workspace/layers/application/ ./
USER arca
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "arca.jar"]
