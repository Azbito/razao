#!/usr/bin/env bash
# Sobe (ou atualiza) a demonstração. Uso: deploy/demo/up.sh [domínio]
# Sem domínio, usa o IP público do servidor com o sslip.io, que resolve sozinho.
set -euo pipefail
cd "$(dirname "$0")/../.."
env_file=deploy/demo/.env

if [ ! -f "$env_file" ]; then
  domain="${1:-$(curl -fsS https://api.ipify.org | tr . -).sslip.io}"
  secret() { openssl rand -base64 32 | tr -d '/+=' ; }
  umask 077
  cat > "$env_file" <<VARS
DOMAIN=$domain
POSTGRES_PASSWORD=$(secret)
KEYCLOAK_ADMIN_PASSWORD=$(secret)
KEYCLOAK_CLIENT_SECRET=$(secret)
STORAGE_SECRET=$(secret)
AUTH_SECRET=$(secret)
RAZAO_SECRETS_KEY=$(openssl rand -base64 32)
# O sistema aparece já em 2027, com a CBS valendo.
RAZAO_CLOCK_OFFSET=P120D
VARS
fi
set -a; . "$env_file"; set +a

# O realm de desenvolvimento, com o endereço público, outro segredo e sem o login por senha direta.
python3 - <<'PY'
import json, os
realm = json.load(open("docker/keycloak/realm-razao.json", encoding="utf-8"))
url = "https://" + os.environ["DOMAIN"]
realm["sslRequired"] = "external"
realm["clients"] = [c for c in realm["clients"] if c["clientId"] == "razao-web"]
web = realm["clients"][0]
web["secret"] = os.environ["KEYCLOAK_CLIENT_SECRET"]
web["redirectUris"] = [url + "/*"]
web["webOrigins"] = [url]
web["attributes"]["post.logout.redirect.uris"] = url + "/*"
json.dump(realm, open("deploy/demo/realm.generated.json", "w", encoding="utf-8"), ensure_ascii=False, indent=2)
PY
chmod 644 deploy/demo/realm.generated.json

docker compose --env-file "$env_file" -f docker-compose.yml -f deploy/demo/docker-compose.demo.yml up -d --build --wait caddy
echo "No ar em https://$DOMAIN"
