FROM maven:3.9-eclipse-temurin-25-noble AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package && \
    JAR=$(ls target/*.jar | grep -v 'plain\.jar$' | head -n 1) && \
    cp "$JAR" /build/app.jar

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
RUN groupadd --system app && \
    useradd --system --gid app --home-dir /app --create-home app && \
    mkdir -p /app/uploads /app/private-uploads /app/verification-uploads && \
    chown -R app:app /app
COPY --from=build --chown=app:app /build/app.jar /app/app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=60.0 -XX:+ExitOnOutOfMemoryError -Dserver.port=${PORT:-8080} -jar /app/app.jar"]