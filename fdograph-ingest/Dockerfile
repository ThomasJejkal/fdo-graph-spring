# Built from the repository root, because the Gradle build spans all modules:
#   docker build -f fdograph-ingest/Dockerfile .
#
# Run it with the FDO data mounted at /data and the Neo4j access information as environment variables:
#   docker run --rm -v ./data:/data -e NEO4J_URI=bolt://host.docker.internal:7687 -e NEO4J_PASSWORD=... \
#       fdograph-ingest fdos mappings

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew \
 && ./gradlew :fdograph-ingest:bootJar --no-daemon -x test \
 && find fdograph-ingest/build/libs -name 'fdograph-ingest-*.jar' ! -name '*-plain.jar' ! -name '*-test-fixtures.jar' -exec cp {} /app.jar \;

FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
ENV FDOGRAPH_DATA_DIR=/data
RUN useradd --system --uid 10001 fdograph \
 && mkdir /data \
 && chown fdograph /data
USER fdograph
VOLUME ["/data"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
CMD ["fdos", "mappings"]
