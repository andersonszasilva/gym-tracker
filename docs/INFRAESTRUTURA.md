# Gym Tracker — Infraestrutura Azure (Development)

> Status: **rascunho v0.1** · Ver também [ESPECIFICACAO.md](ESPECIFICACAO.md) · [DEPLOY.md](DEPLOY.md) (passo a passo) · [arquitetura.drawio](arquitetura.drawio) (diagramas)

## 1. Decisões

| Configuração | Decisão |
|--------------|---------|
| Subscription | Azure Free |
| Resource Group | `rg-gymtracker-dev` |
| Região | `brazilsouth` (validar disponibilidade e quota de cada serviço — ver §5) |
| IaC | Terraform ≥ 1.9 (provider `azurerm` ~> 5.16) |
| Container Registry | Azure Container Registry — SKU **Basic** |
| Kubernetes | AKS — **tier Free** do control plane |
| Banco | Azure Database for PostgreSQL **Flexible Server** — Burstable **B1ms** |
| Backend | Spring Boot (imagem no ACR, deploy no AKS) |
| Ambiente | `dev` |

## 2. Topologia

```
                Internet
                    │
          ┌─────────▼──────────┐
          │ Public IP + LB      │  (criado pelo AKS / ingress)
          └─────────┬──────────┘
┌───────────────────┼─────────────────── vnet-gymtracker-dev (10.10.0.0/16) ─┐
│  snet-aks (10.10.0.0/22)                                                    │
│   ┌───────────────▼─────────────┐                                           │
│   │ AKS aks-gymtracker-dev      │   pull   ┌──────────────────────┐         │
│   │  ingress (app routing)      │◄─────────┤ ACR acrgymtrackerdev │ (fora   │
│   │  ns gymtracker:             │ AcrPull  └──────────────────────┘  da VNet)
│   │   Deployment backend (x1)   │                                           │
│   └───────────────┬─────────────┘                                           │
│                   │ 5432 (privado)                                          │
│  snet-postgres (10.10.4.0/24, delegada a Microsoft.DBforPostgreSQL)         │
│   ┌───────────────▼─────────────┐                                           │
│   │ psql-gymtracker-dev (B1ms)  │  Private DNS: *.private.postgres.         │
│   └─────────────────────────────┘               database.azure.com          │
└─────────────────────────────────────────────────────────────────────────────┘
```

- PostgreSQL com **VNet integration** (acesso privado), sem endpoint público.
- AKS com identidade gerenciada; a kubelet identity recebe `AcrPull` no ACR (sem credencial de registry no cluster).
- Para acessar o banco do notebook: `kubectl port-forward` via pod utilitário, ou habilitar temporariamente uma regra de firewall pública (evitar).

## 3. Nomenclatura e tags

Padrão: `<tipo>-gymtracker-dev` (CAF). Recursos sem hífen permitido usam o nome concatenado.

| Recurso | Nome |
|---------|------|
| Resource Group | `rg-gymtracker-dev` |
| VNet | `vnet-gymtracker-dev` |
| AKS | `aks-gymtracker-dev` |
| ACR | `acrgymtrackerdev` (globalmente único — pode precisar de sufixo) |
| PostgreSQL | `psql-gymtracker-dev` |
| Log Analytics (opcional) | `log-gymtracker-dev` |
| Storage do tfstate | `stgymtrackertfstate` (RG separado: `rg-gymtracker-tfstate`) |

Tags em todos os recursos: `project=gymtracker`, `env=dev`, `managed-by=terraform`.

## 4. Dimensionamento (dev, custo mínimo)

| Recurso | Configuração |
|---------|--------------|
| AKS | 1 node pool system, **1 nó `Standard_D2als_v7`** (2 vCPU / 4 GiB — mínimo aceito para system pool), sem autoscaler, `sku_tier = "Free"`. A série B (`B2s`) não é liberada para AKS em assinaturas de avaliação em Brazil South. |
| PostgreSQL | `B_Standard_B1ms`, 32 GiB, versão 16, backup 7 dias, sem HA, sem geo-redundância |
| ACR | Basic, admin user desabilitado |
| Ingress | Add-on *application routing* (NGINX gerenciado), com rate limit por IP: 5 req/s, burst 25, 10 conexões |
| Monitoramento | Container Insights **desligado** no início (Log Analytics cobra por GB ingerido) |

Recursos do pod backend: `requests: 100m CPU / 512Mi` (os add-ons do AKS reservam quase toda a CPU do nó; o NGINX do ingress roda com 1 réplica), `limits: 1 CPU / 768Mi`, `-XX:MaxRAMPercentage=75`.

## 5. Custos e restrições da conta Free — **atenção**

Estimativa detalhada, com valores: [CUSTOS.md](CUSTOS.md).

Pontos a confirmar no portal / [calculadora de preços](https://azure.microsoft.com/pricing/calculator/) antes do `terraform apply`:

1. **O que é gratuito por 12 meses** (conta Free): PostgreSQL Flexible Server **B1ms** (750 h/mês) + 32 GB de storage. ✅ coberto.
2. **O que NÃO é gratuito**:
   - **Nós do AKS**: o tier Free cobre só o control plane. A VM do nó é cobrada (a `B1s` gratuita não atende ao mínimo do system pool).
   - **ACR Basic**: cobrado por dia.
   - **Load Balancer Standard + IP público** do AKS.
   - Discos gerenciados do nó.
   Esses itens consomem o **crédito inicial** (válido 30 dias). Depois disso, a assinatura Free precisa ser convertida para **pay-as-you-go** para o AKS continuar rodando (os serviços "12 meses grátis" continuam grátis).
3. **Quota de vCPU**: assinaturas Free/Trial têm quota regional baixa. Verificar com
   `az vm list-usage --location brazilsouth -o table` (famílias `Total Regional vCPUs` e `Standard BS Family`).
4. **Brazil South é mais cara** que regiões dos EUA (≈ 30–50% em VMs). Se custo pesar, `eastus2` é alternativa; a latência para o dev é irrelevante.
5. **Economia**: desligar o cluster fora do horário de uso — `az aks stop -g rg-gymtracker-dev -n aks-gymtracker-dev` (o control plane Free e o banco continuam; o banco também pode ser parado por até 7 dias com `az postgres flexible-server stop`).
6. Criar um **Budget** com alerta (ex.: 50/80/100% de um valor mensal definido) — incluído no Terraform.

## 6. Estrutura Terraform

```
infra/terraform/
├── bootstrap/            # roda 1x, state local: RG + Storage Account do tfstate
├── modules/
│   ├── network/          # VNet, subnets, private DNS zone
│   ├── acr/
│   ├── aks/              # cluster, node pool, AcrPull role assignment
│   └── postgres/         # flexible server, database, configurações
└── envs/
    └── dev/
        ├── main.tf       # composição dos módulos
        ├── backend.tf    # azurerm backend (state remoto)
        ├── variables.tf
        ├── terraform.tfvars
        └── outputs.tf    # nomes, FQDN do banco, login server do ACR
```

- **State remoto** em Azure Storage (container `tfstate`, blob `dev.tfstate`, lock via lease nativo).
- Versões fixadas: `required_version`, `azurerm ~> 5.16` e `.terraform.lock.hcl` versionado.
- **Senha do PostgreSQL** gerada com `random_password` e exposta só como output sensível. O Terraform **não** gerencia recursos dentro do cluster: o script `infra/scripts/k8s-secrets.sh` lê os outputs e cria os Secrets `gymtracker-db` e `gymtracker-api`.
- No MVP a aplicação conecta com o usuário administrador do servidor. Criar um usuário próprio da aplicação, com privilégios mínimos, é uma melhoria planejada.
  Evolução: Azure Key Vault + Secrets Store CSI Driver, ou autenticação Entra ID no PostgreSQL com Workload Identity (sem senha).
- `terraform fmt`, `validate` e `tflint` antes de cada `apply`.

## 7. Deploy da aplicação

1. Build da imagem: `backend` → `acrgymtrackerdev.azurecr.io/gymtracker-backend:<git-sha>` (nunca `latest` no deploy).
2. Push: `az acr login` + `docker push` (ou `az acr build`, que constrói no próprio ACR).
3. Manifests em `infra/k8s/base/` (Kustomize): `Namespace`, `ConfigMap`, `Deployment`, `Service`, `Ingress`. No deploy, um overlay temporário (`infra/k8s/.deploy/`) define a imagem e a tag. Os Secrets ficam fora do repositório.
4. Migrações do banco: **Flyway na inicialização** da aplicação (suficiente com 1 réplica no dev).
5. Probes: `readiness` → `/actuator/health/readiness`, `liveness` → `/actuator/health/liveness`.
6. CI/CD: `.github/workflows/ci.yml` roda testes, build da imagem e `terraform validate` a cada push/PR. `deploy-dev.yml` faz o deploy manual (OIDC → `az acr build` → `kubectl apply -k`).

### Primeiro provisionamento (passo a passo)

```bash
az login && az account set -s <subscription-id>
# 1. state remoto (1x)
cd infra/terraform/bootstrap
terraform init && terraform apply -var subscription_id=<id>
terraform output -raw backend_config > ../envs/dev/backend.hcl
# 2. ambiente
cd ../envs/dev
cp terraform.tfvars.example terraform.tfvars   # preencher
terraform init -backend-config=backend.hcl
terraform plan -out tf.plan && terraform apply tf.plan
# 3. cluster
az aks get-credentials -g rg-gymtracker-dev -n aks-gymtracker-dev
../../../scripts/k8s-secrets.sh
../../../scripts/deploy.sh
```

## 8. Ambiente local

`docker compose` com PostgreSQL 16 para desenvolvimento; perfil Spring `local`. Testes de integração usam Testcontainers — não dependem do Azure.

O app Android roda no emulador (`Medium_Phone_API_37.0`) e acessa a API local em `http://10.0.2.2:8081/`, o endereço do host visto pelo emulador. Detalhes em [ESPECIFICACAO.md §10.2](ESPECIFICACAO.md#102-comunicação-com-a-api).
