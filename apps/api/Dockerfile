# syntax=docker/dockerfile:1.7
# ---------------------------------------------------------------- build
FROM eclipse-temurin:25-jdk AS build
# O mvnw baixa o próprio wrapper com wget ou curl, e a imagem do JDK não traz nenhum dos dois.
RUN apt-get update && apt-get install -y --no-install-recommends wget && rm -rf /var/lib/apt/lists/*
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
# 8080: API   9102: saúde e métricas (não publicar)
EXPOSE 8080 9102
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
