FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn clean package -DskipTests

FROM caddy:2 AS gateway

FROM eclipse-temurin:25-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar
COPY --from=gateway /usr/bin/caddy /usr/bin/caddy
COPY Caddyfile /app/Caddyfile
COPY start.sh /app/start.sh

EXPOSE 8080

ENTRYPOINT ["/bin/bash", "/app/start.sh"]
