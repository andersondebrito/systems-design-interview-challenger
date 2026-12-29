# Build the jar first:
#   ./mvnw -f case-studies/multi-tenant-recruitment/pom.xml -B package
# Host publishing must stay on loopback.
FROM eclipse-temurin:21.0.13.1_2-jre-noble
RUN groupadd --system app && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app
WORKDIR /app
COPY target/multi-tenant-recruitment.jar /app/app.jar
USER app
EXPOSE 8093
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
