# Backend image for Render (or any Docker host).
# Build stage: Maven downloads dependencies and builds the jar.
# On a normal machine / on Render this works with plain `mvn package`;
# it was not built in this sandbox because Docker is not installed here.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q package -DskipTests=false

# Runtime stage: only the JRE and the built jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# Render sets PORT and SPRING_PROFILES_ACTIVE=mysql via render.yaml.
ENTRYPOINT ["java", "-jar", "app.jar"]
