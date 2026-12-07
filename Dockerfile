FROM maven:3.9-eclipse-temurin-25 AS maven
FROM eclipse-temurin:27-jdk AS build
COPY --from=maven /usr/share/maven /usr/share/maven
WORKDIR /workspace
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 /usr/share/maven/bin/mvn --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:27-jre
LABEL org.opencontainers.image.source="https://github.com/jensGiehl/oathsworn-dice"
WORKDIR /app
COPY --from=build /workspace/target/oathsworn-dice.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
