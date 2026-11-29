#!/usr/bin/env bash
# Sobe o Razão inteiro num Kubernetes local (kind): operadores CloudNativePG e Strimzi,
# Keycloak, calculadora da Receita e a API.
# Requisitos: docker, kind, kubectl, helm. No Windows, rode pelo Git Bash ou WSL.
set -euo pipefail
cd "$(dirname "$0")/../.."

NS=razao
CLUSTER=razao

if ! kind get clusters | grep -qx "$CLUSTER"; then
  kind create cluster --config deploy/kind/kind-config.yaml
fi

echo ">> Operadores"
helm repo add cnpg https://cloudnative-pg.github.io/charts >/dev/null
helm repo update >/dev/null
helm upgrade --install cnpg cnpg/cloudnative-pg -n cnpg-system --create-namespace --wait
helm upgrade --install strimzi oci://quay.io/strimzi-helm/strimzi-kafka-operator \
  -n strimzi --create-namespace --set watchAnyNamespace=true --wait

echo ">> Imagens"
docker build -t ghcr.io/azbito/razao:dev apps/api
docker build -t ghcr.io/azbito/calculadora-rtc:1.7.3 apps/calculadora
kind load docker-image ghcr.io/azbito/razao:dev ghcr.io/azbito/calculadora-rtc:1.7.3 --name "$CLUSTER"

echo ">> Infra (Kafka, Keycloak, MinIO)"
kubectl create namespace "$NS" --dry-run=client -o yaml | kubectl apply -f -
kubectl -n "$NS" create configmap keycloak-realm --from-file=docker/keycloak/realm-razao.json \
  --dry-run=client -o yaml | kubectl apply -f -
kubectl -n "$NS" apply -f deploy/infra/
kubectl -n "$NS" wait kafka/razao-kafka --for=condition=Ready --timeout=600s

echo ">> Razão (Helm)"
helm upgrade --install razao deploy/helm/razao -n "$NS" -f deploy/kind/values-kind.yaml --wait --timeout 15m

cat <<EOF

Pronto. Em dois terminais:
  kubectl -n $NS port-forward svc/razao 8080:8080
  kubectl -n $NS port-forward svc/keycloak 8180:8080
  kubectl -n $NS port-forward svc/minio 9000:9000      # para abrir as URLs dos logos
Depois siga apps/api/http/razao.http (ou o README) para pegar um token e chamar a API.
EOF
