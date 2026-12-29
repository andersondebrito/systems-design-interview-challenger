# Build the jar first:
#   ./mvnw -f case-studies/event-ingestion-analytics/pom.xml -B package
# Host publishing must stay on loopback.
FROM eclipse-temurin:21.0.13.1_2-jre-noble
RUN groupadd --system app && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app
WORKDIR /app
COPY target/event-ingestion-analytics.jar /app/app.jar
USER app
EXPOSE 8095
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
