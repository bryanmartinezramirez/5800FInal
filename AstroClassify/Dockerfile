# syntax=docker/dockerfile:1
FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
COPY references references
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /data && chown 65532:65532 /data
COPY --from=build /src/target/astroclassify-1.0.0.jar app.jar
USER 65532:65532
EXPOSE 8088
ENTRYPOINT ["java","-XX:MaxRAMPercentage=65","-jar","/app/app.jar"]
