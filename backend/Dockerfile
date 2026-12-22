# Packs the jar that ./mvnw verify has built and tested; it does not build anything itself.
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/elan-app-*.jar app.jar
# Any number but 0: the app does not run as root.
USER 10001
EXPOSE 8080
# The rest of the memory limit is for everything Java keeps outside its heap.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
