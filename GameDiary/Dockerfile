# syntax=docker/dockerfile:1
FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package
FROM eclipse-temurin:17-jre
ARG MODULE
WORKDIR /app
RUN mkdir -p /data && chown 65532:65532 /data
COPY --from=build /src/${MODULE}/target/${MODULE}-1.0.0.jar app.jar
USER 65532:65532
ENTRYPOINT ["java","-XX:MaxRAMPercentage=65","-jar","/app/app.jar"]
