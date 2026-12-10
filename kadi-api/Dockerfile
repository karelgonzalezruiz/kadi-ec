# Imagen de la API de KADI: compila con el wrapper de Gradle y corre en un JRE 17.
FROM eclipse-temurin:17-jdk AS compilacion
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=compilacion /src/build/libs/kadi-api.jar kadi-api.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/kadi-api.jar"]
