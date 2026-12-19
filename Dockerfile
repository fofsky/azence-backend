# syntax=docker/dockerfile:1

FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /src

COPY pom.xml .
COPY platform/pom.xml platform/pom.xml
COPY app/pom.xml app/pom.xml
COPY platform/src platform/src
COPY app/src app/src

RUN mvn -pl app -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 10001 --home /app --shell /usr/sbin/nologin agence

COPY --from=build /src/app/target/app-0.1.0.jar /app/app.jar

USER agence
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
