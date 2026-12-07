FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/ApexJungle.jar /app/ApexJungle.jar
RUN mkdir -p /data
ENV DATABASE_PATH=/data/ApexJungle.db
VOLUME ["/data"]
CMD ["java", "-jar", "/app/ApexJungle.jar"]
