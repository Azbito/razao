#!/usr/bin/env bash
# Apaga o que os visitantes fizeram e sobe de novo. Os certificados HTTPS ficam.
set -euo pipefail
cd "$(dirname "$0")/../.."
compose=(docker compose --env-file deploy/demo/.env -f docker-compose.yml -f deploy/demo/docker-compose.demo.yml)
"${compose[@]}" down
docker volume rm -f razao_pgdata razao_miniodata
deploy/demo/up.sh
