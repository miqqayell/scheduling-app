# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY scheduler-core/pom.xml scheduler-core/
COPY scheduler-app/pom.xml scheduler-app/
COPY scheduler-core/src scheduler-core/src
COPY scheduler-app/src scheduler-app/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl scheduler-app -am -DskipTests package

FROM eclipse-temurin:21-jre-noble
RUN useradd --system --uid 10001 --create-home app
WORKDIR /app
COPY --from=build /build/scheduler-app/target/scheduler-app.jar app.jar
USER app
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 --enable-native-access=ALL-UNNAMED"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
