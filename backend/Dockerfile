# DEP-02: ảnh Docker cho backend (Render). Giai đoạn 1 build, giai đoạn 2 chỉ chạy.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --no-create-home app
COPY --from=build /build/target/backend-0.0.1-SNAPSHOT.jar /app/app.jar
USER app
# Máy chỉ có 512 MB RAM
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -Xss512k"
# Cổng thật lấy từ biến PORT (mặc định 8080)
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
