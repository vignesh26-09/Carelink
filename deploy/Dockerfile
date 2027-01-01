# Build React and extract the Boot archive into independently reusable image layers.
FROM node:22-alpine@sha256:83d923b3c7447fd998cbada9d918d67f64efc7375a104f4ce681f0e8cd496400 AS frontend-build
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.10.2-eclipse-temurin-27@sha256:f290c21ed5f807f94c4d9cb4bfd7d73fa2be3b3905ee508130352935eea0e23f AS backend-build
WORKDIR /app
COPY backend/.mvn/ .mvn/
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw
COPY backend/src/ src/
COPY --from=frontend-build /frontend/dist/ src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -q -DskipTests package
RUN cp target/carelink-0.0.1-SNAPSHOT.jar application.jar && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
WORKDIR /app
COPY --from=backend-build /app/extracted/dependencies/ ./
COPY --from=backend-build /app/extracted/spring-boot-loader/ ./
COPY --from=backend-build /app/extracted/snapshot-dependencies/ ./
COPY --from=backend-build /app/extracted/application/ ./
COPY deploy/scripts/docker-entrypoint.sh ./docker-entrypoint.sh
COPY deploy/scripts/healthcheck.sh ./healthcheck.sh
ENV PORT=10000 JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Djava.awt.headless=true"
RUN apt-get update && apt-get upgrade -y --no-install-recommends && rm -rf /var/lib/apt/lists/* \
    && mv application.jar app.jar && mkdir -p /app/data/uploads && chown -R 10001:10001 /app/data
USER 10001:10001
EXPOSE 10000
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=4 CMD ["bash", "/app/healthcheck.sh"]
ENTRYPOINT ["sh", "/app/docker-entrypoint.sh"]
