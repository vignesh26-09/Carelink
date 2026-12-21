# Build React and embed it in the Spring Boot JAR so the UI and API share one origin.
FROM node:22-alpine AS frontend-build
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend-build
WORKDIR /app
COPY backend/.mvn/ .mvn/
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw
COPY backend/src/ src/
COPY --from=frontend-build /frontend/dist/ src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend-build /app/target/*.jar app.jar
COPY deploy/scripts/docker-entrypoint.sh ./docker-entrypoint.sh
ENV PORT=10000
RUN mkdir -p /app/data/uploads && chown -R 10001:10001 /app/data
USER 10001:10001
EXPOSE 10000
ENTRYPOINT ["sh", "/app/docker-entrypoint.sh"]
