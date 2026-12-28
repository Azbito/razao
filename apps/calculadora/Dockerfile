# syntax=docker/dockerfile:1.7
# Imagem da Calculadora de Tributos da Receita Federal (regime regular), a partir do código-fonte
# oficial: https://github.com/ReceitaFederal/calculadora-rtc-regime-regular (licença MIT).
# O código não é copiado para este repositório: é baixado na versão fixada e compilado aqui.

# ---------------------------------------------------------------- build
FROM eclipse-temurin:25-jdk AS build
ARG CALCULATOR_VERSION=1.7.3
# wget: é com ele que o mvnw baixa o próprio wrapper.
RUN apt-get update && apt-get install -y --no-install-recommends git wget && rm -rf /var/lib/apt/lists/*
WORKDIR /src
RUN git clone --depth 1 --branch "${CALCULATOR_VERSION}" \
      https://github.com/ReceitaFederal/calculadora-rtc-regime-regular.git .
# Gera o banco SQLite com as tabelas oficiais (alíquotas, cClassTrib, NCM/NBS...) e empacota.
RUN --mount=type=cache,target=/root/.m2 \
    mkdir -p calculadora/db \
 && ./mvnw -B -q flyway:migrate -Dflyway.configFiles=./flyway/flyway-pro.conf \
 && ./mvnw -B -q -DskipTests package

# ---------------------------------------------------------------- runtime
FROM eclipse-temurin:25-jre
ARG CALCULATOR_VERSION=1.7.3
LABEL org.opencontainers.image.source="https://github.com/ReceitaFederal/calculadora-rtc-regime-regular" \
      org.opencontainers.image.version="${CALCULATOR_VERSION}" \
      org.opencontainers.image.licenses="MIT"
RUN groupadd --system --gid 10001 calc && useradd --system --uid 10001 --gid calc calc
WORKDIR /app
COPY --from=build /src/target/api-regime-geral.jar app.jar
COPY --from=build /src/calculadora/db/ calculadora/db/
USER 10001
# 8080: API (/api/calculadora/...)  9101: actuator (/health, /metrics)
EXPOSE 8080 9101
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-Dspring.profiles.active=offline", "-jar", "app.jar"]
