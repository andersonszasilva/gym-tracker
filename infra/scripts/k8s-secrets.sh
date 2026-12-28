#!/usr/bin/env bash
# Cria/atualiza os Secrets da aplicação no AKS a partir dos outputs do Terraform.
# Pré-requisitos: az login, terraform apply em envs/dev, kubectl apontando para o cluster
#   (az aks get-credentials -g rg-gymtracker-dev -n aks-gymtracker-dev).
set -euo pipefail
cd "$(dirname "$0")/../terraform/envs/dev"

NS=gymtracker
tf() { terraform output -raw "$1"; }

kubectl get namespace "$NS" >/dev/null 2>&1 || kubectl create namespace "$NS"

kubectl -n "$NS" create secret generic gymtracker-db \
  --from-literal=SPRING_DATASOURCE_URL="$(tf jdbc_url)" \
  --from-literal=SPRING_DATASOURCE_USERNAME="$(tf postgres_admin_login)" \
  --from-literal=SPRING_DATASOURCE_PASSWORD="$(tf postgres_admin_password)" \
  --dry-run=client -o yaml | kubectl apply -f -

# Credencial da API: gerada uma única vez; reexecutar o script não a troca.
if ! kubectl -n "$NS" get secret gymtracker-api >/dev/null 2>&1; then
  API_PASSWORD="$(openssl rand -base64 24 | tr -d '/+=')"
  kubectl -n "$NS" create secret generic gymtracker-api \
    --from-literal=APP_SECURITY_USERNAME=owner \
    --from-literal=APP_SECURITY_PASSWORD="$API_PASSWORD"
  echo "Credencial da API criada. Usuário: owner"
  echo "Senha (guarde agora): $API_PASSWORD"
else
  echo "Secret gymtracker-api já existe; mantido."
fi
