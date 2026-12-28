#!/usr/bin/env bash
# Build da imagem no próprio ACR (não precisa de Docker local) e deploy no AKS.
#   ./infra/scripts/deploy.sh            -> tag = commit atual
#   ./infra/scripts/deploy.sh v0.1.0
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TAG="${1:-$(git -C "$ROOT" rev-parse --short HEAD)}"
ACR="${ACR_NAME:-$(terraform -chdir="$ROOT/infra/terraform/envs/dev" output -raw acr_name)}"
IMAGE="$ACR.azurecr.io/gymtracker-backend"

az acr build --registry "$ACR" --image "gymtracker-backend:$TAG" "$ROOT/backend"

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
