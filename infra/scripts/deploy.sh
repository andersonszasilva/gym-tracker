#!/usr/bin/env bash
# Build da imagem (no ACR ou com o Docker local, ver BUILDER) e deploy no AKS.
#   ./infra/scripts/deploy.sh            -> tag = commit atual
#   ./infra/scripts/deploy.sh v0.1.0
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TAG="${1:-$(git -C "$ROOT" rev-parse --short HEAD)}"
ACR="${ACR_NAME:-$(terraform -chdir="$ROOT/infra/terraform/envs/dev" output -raw acr_name)}"
IMAGE="$ACR.azurecr.io/gymtracker-backend"

# BUILDER=acr    -> build no ACR (ACR Tasks)
# BUILDER=docker -> build com o Docker local e push para o ACR
# BUILDER=auto   -> (padrão) tenta o ACR; se falhar, usa o Docker local.
#   Assinaturas de avaliação costumam ter o ACR Tasks bloqueado (TasksOperationsNotAllowed).
BUILDER="${BUILDER:-auto}"

docker_build() {
  az acr login --name "$ACR"
  docker build --platform linux/amd64 -t "$IMAGE:$TAG" "$ROOT/backend"
  docker push "$IMAGE:$TAG"
}

case "$BUILDER" in
  acr) az acr build --registry "$ACR" --image "gymtracker-backend:$TAG" "$ROOT/backend" ;;
  docker) docker_build ;;
  auto)
    if ! az acr build --registry "$ACR" --image "gymtracker-backend:$TAG" "$ROOT/backend"; then
      echo "az acr build falhou; usando o Docker local." >&2
      docker_build
    fi ;;
  *) echo "BUILDER inválido: $BUILDER (use acr, docker ou auto)" >&2; exit 2 ;;
esac

# Cluster de 1 nó: 1 réplica do NGINX do add-on application routing basta.
# O padrão são 2, de 500m de CPU cada, e assim o backend não cabe no nó.
kubectl patch nginxingresscontroller default --type merge \
  -p '{"spec":{"scaling":{"minReplicas":1,"maxReplicas":1}}}'

# Overlay efêmero que só fixa a imagem sobre a base.
OVERLAY="$ROOT/infra/k8s/.deploy"
mkdir -p "$OVERLAY"
cat > "$OVERLAY/kustomization.yaml" <<YAML
apiVersion: kustomize.config.k8s.io/v1beta1
kind: Kustomization
resources:
  - ../base
images:
  - name: gymtracker-backend
    newName: $IMAGE
    newTag: "$TAG"
YAML
kubectl apply -k "$OVERLAY"

kubectl -n gymtracker rollout status deployment/gymtracker-backend --timeout=5m
kubectl -n gymtracker get ingress gymtracker-backend
