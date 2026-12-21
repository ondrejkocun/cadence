# Cadence – jeden artefakt: webový klient (React) zostavený do statických zdrojov Spring Boot aplikácie.

# 1. webový klient
FROM node:22-alpine AS klient
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2. aplikačný server
FROM maven:3.9-eclipse-temurin-17 AS server
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=klient /app/backend/src/main/resources/static ./src/main/resources/static
ARG COMMIT=neznamy
RUN mvn -q -B package -DskipTests -Dcommit="${COMMIT:-neznamy}"

# 3. beh
FROM eclipse-temurin:17-jre
WORKDIR /app
ENV TZ=Europe/Bratislava
RUN useradd --system cadence && mkdir -p /data/subory && chown cadence /data/subory
COPY --from=server /app/backend/target/cadence.jar app.jar
USER cadence
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
