# Built from the repository root, because the Gradle build spans all modules:
#   docker build -f fdograph-api/Dockerfile .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew \
 && ./gradlew :fdograph-api:bootJar --no-daemon -x test \
 && find fdograph-api/build/libs -name 'fdograph-api-*.jar' ! -name '*-plain.jar' -exec cp {} /app.jar \;

FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
RUN useradd --system --uid 10001 fdograph
USER fdograph
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
