# syntax=docker/dockerfile:1.7
# ---------------------------------------------------------------- build
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package \
 && java -Djarmode=tools -jar target/razao.jar extract --layers --launcher --destination /extraido

# ---------------------------------------------------------------- runtime
FROM eclipse-temurin:25-jre
RUN groupadd --system --gid 10001 razao && useradd --system --uid 10001 --gid razao razao
WORKDIR /app
# Camadas do Spring Boot: dependências mudam pouco e ficam em cache entre builds.
COPY --from=build /extraido/dependencies/ ./
COPY --from=build /extraido/spring-boot-loader/ ./
COPY --from=build /extraido/snapshot-dependencies/ ./
COPY --from=build /extraido/application/ ./
USER 10001
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
