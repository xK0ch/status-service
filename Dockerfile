FROM gradle:9.9.4-jdk25-alpine AS build
WORKDIR /app

COPY build.gradle settings.gradle gradle.properties ./
RUN gradle dependencies --no-daemon

COPY src ./src
RUN gradle bootJar --no-daemon

FROM eclipse-temurin:25.0.5.1_2-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
