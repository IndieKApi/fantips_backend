FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY target/fantips-backend.jar app.jar
EXPOSE 7070
ENTRYPOINT ["java", "-jar", "app.jar", "--spring.profiles.active=prod"]