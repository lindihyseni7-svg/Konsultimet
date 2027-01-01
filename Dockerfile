FROM node:22-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS jar
WORKDIR /app
COPY pom.xml ./
COPY src ./src
COPY --from=web /web/dist ./web/dist
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
ENV TZ=Europe/Belgrade PORT=5200
RUN useradd -m konsultimet
USER konsultimet
WORKDIR /home/konsultimet
COPY --from=jar /app/target/konsultimet.jar ./
COPY --from=jar /app/target/lib ./lib
EXPOSE 5200
CMD ["java", "-XX:MaxRAMPercentage=60", "-Xss256k", "-jar", "konsultimet.jar"]
