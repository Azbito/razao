@echo off
setlocal
title Razao - backend (API, Keycloak, Postgres, Kafka, calculadora)
cd /d "%~dp0"

where docker >nul 2>nul
if errorlevel 1 (
  echo.
  echo Docker nao encontrado. Instale o Docker Desktop e abra ele antes de rodar este script.
  pause
  exit /b 1
)

echo Subindo Keycloak, Postgres, Kafka, MinIO, a calculadora da Receita e a API.
echo A primeira vez compila a API e a calculadora: pode levar uns 10 minutos.
docker compose up -d --build --wait razao
if errorlevel 1 (
  echo Algo nao subiu. Veja com: docker compose ps
  pause
  exit /b 1
)
echo.
echo Tudo no ar. Keycloak: http://localhost:8180  API: http://localhost:8080/swagger-ui.html
echo Agora e so entrar em http://localhost:3000/login
pause
