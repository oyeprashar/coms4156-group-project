# AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan.
#
# Container image for the ticketing service, used for Google Cloud Run (docs/DEPLOYMENT.md).
# Build: docker build -t ticketing .
# Run:   docker run -p 8080:8080 -e DB_URL=... -e DB_USER=... -e DB_PASSWORD=... ticketing
# No configuration or secrets are baked in; everything comes from environment variables.

FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY config config
COPY src src
# Tests and analysis run in CI; the image build only packages the application.
RUN ./gradlew --no-daemon bootJar -x test \
    && cp "$(find build/libs -name '*.jar' ! -name '*-plain.jar')" app.jar

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 ticketing
COPY --from=build /workspace/app.jar app.jar
USER ticketing
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
