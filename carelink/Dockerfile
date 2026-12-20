# Build React and embed it in the Spring Boot JAR so the UI and API share one origin.
FROM node:22-alpine AS frontend-build
WORKDIR /frontend
COPY Frontend/package.json Frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY Frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend-build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q dependency:go-offline
COPY src/ src/
COPY --from=frontend-build /frontend/dist/ src/main/resources/static/
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend-build /app/target/*.jar app.jar
COPY scripts/docker-entrypoint.sh ./docker-entrypoint.sh
ENV SPRING_PROFILES_ACTIVE=prod PORT=10000
USER 10001:10001
EXPOSE 10000
ENTRYPOINT ["sh", "/app/docker-entrypoint.sh"]
