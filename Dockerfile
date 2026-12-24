FROM eclipse-temurin:17-jre

WORKDIR /app

COPY target/AffiliatLink-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8081

USER 10001:10001

ENTRYPOINT ["java", "-jar", "app.jar"]