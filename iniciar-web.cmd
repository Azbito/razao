@echo off
setlocal
title Razao - front (apps/web)
cd /d "%~dp0"

where node >nul 2>nul
if errorlevel 1 (
  echo.
  echo Node.js nao encontrado. Instale o Node 24 LTS em https://nodejs.org e rode de novo.
  pause
  exit /b 1
)

if not exist "apps\web\.env.local" (
  echo Criando apps\web\.env.local com um AUTH_SECRET novo...
  powershell -NoProfile -Command "$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); (Get-Content apps\web\.env.example) -replace '^AUTH_SECRET=.*', ('AUTH_SECRET=' + [Convert]::ToBase64String($b)) | Set-Content -Encoding ascii apps\web\.env.local"
)

echo Instalando dependencias (primeira vez demora um pouco)...
call npx -y pnpm@10.28.0 install
if errorlevel 1 (
  echo Falhou a instalacao das dependencias.
  pause
  exit /b 1
)

echo.
echo Abrindo http://localhost:3000/login em alguns segundos...
start "" cmd /c "timeout /t 12 >nul & start http://localhost:3000/login"
call npx -y pnpm@10.28.0 dev
pause
