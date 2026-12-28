FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY products-service/pom.xml products-service/pom.xml
COPY applications-service/pom.xml applications-service/pom.xml
COPY products-service/src products-service/src
COPY applications-service/src applications-service/src
ARG SERVICE
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp -pl ${SERVICE} -am package -DskipTests && cp ${SERVICE}/target/${SERVICE}-1.0.0.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app && apk add --no-cache wget
WORKDIR /app
COPY --from=build --chown=app:app /app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
