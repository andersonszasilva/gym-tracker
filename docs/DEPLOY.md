# Gym Tracker — Roteiro do primeiro deploy na Azure

> Passo a passo para colocar o backend no AKS e o app Android usando a API na nuvem. Ver também [INFRAESTRUTURA.md](INFRAESTRUTURA.md) (arquitetura) e [CUSTOS.md](CUSTOS.md) (quanto custa).

**Quem faz cada passo**
- 👤 **Você.** Login no navegador, decisões e comandos que criam ou apagam recursos na Azure.
- 🤖 **Claude.** Ajustes de código, checagens e leitura de saídas. Comandos que criam recursos só rodam com a sua aprovação.

**Tempo estimado:** 1h30 a 2h na primeira vez, quase tudo esperando a Azure criar os recursos.
**Custo enquanto estiver no ar:** ≈ US$ 4,50/dia em Brazil South, pago pelo crédito de US$ 200.

---

## Etapa 1 — Preparar a máquina

- [ ] 👤 **Instalar a CLI da Azure e o kubectl** (Fedora):
  ```bash
  sudo dnf install -y azure-cli kubernetes-client
  az version && kubectl version --client
  ```
- [ ] 🤖 Conferir o que já está instalado: Terraform ≥ 1.9 (há o 1.17) e Docker (há o 29). Também conferir que `git status` está limpo, porque a tag da imagem é o commit atual.

## Etapa 2 — Preparar a assinatura

- [ ] 👤 **Entrar na Azure** (abre o navegador):
  ```bash
  az login
  az account show --query "{assinatura:name, id:id, tenant:tenantId}" -o table
  ```
  Anote o **id da assinatura**. Ele vai para o `terraform.tfvars`, que não é versionado.
- [ ] 👤 **Ver até quando vale o crédito** em Portal → *Gerenciamento de Custos* → *Créditos*. O roteiro inteiro cabe com folga em um dia. A preocupação é não deixar o ambiente no ar depois do vencimento (ver Etapa 10).
- [ ] 👤 **Registrar os provedores de recursos.** Em assinatura nova, alguns vêm desligados. Leva alguns minutos:
  ```bash
  for p in Microsoft.ContainerService Microsoft.ContainerRegistry Microsoft.DBforPostgreSQL \
           Microsoft.Network Microsoft.Storage Microsoft.Compute Microsoft.Consumption; do
    az provider register --namespace $p
  done
  az provider list --query "[?registrationState!='Registered' && contains(namespace,'Microsoft.')].namespace" -o tsv | grep -E 'ContainerService|ContainerRegistry|DBforPostgreSQL|Network|Storage|Compute|Consumption' || echo "tudo registrado"
  ```
- [ ] 👤 **Conferir a cota de vCPU.** São precisos 4: 2 do nó, mais 2 do nó extra que o AKS cria durante atualizações.
  ```bash
  az vm list-usage --location brazilsouth -o table | grep -Ei "Total Regional vCPUs|Dalsv7"
  ```
  Se o limite for menor que 4, peça aumento no portal (*Cotas* → *Computação*) ou use outra região (ver Problemas comuns).
- [ ] 👤 **Ver se o nome do ACR está livre.** O nome precisa ser único no mundo:
  ```bash
  az acr check-name -n acrgymtrackerdev -o table
  ```
  Se não estiver disponível, escolha um sufixo (ex.: `acrgymtrackerdevas`) e use esse nome no `terraform.tfvars`.

## Etapa 3 — Criar o armazenamento do state do Terraform (uma vez só)

- [ ] 👤 Criar o RG `rg-gymtracker-tfstate` e a Storage Account (≈ 1 min):
  ```bash
  cd infra/terraform/bootstrap
  terraform init
  terraform apply -var subscription_id=<id-da-assinatura>
  terraform output -raw backend_config > ../envs/dev/backend.hcl
  ```
- [ ] 🤖 Conferir o `backend.hcl` gerado e confirmar que ele está no `.gitignore`.

> O state deste passo fica **local**, em `bootstrap/terraform.tfstate`. Não apague esse arquivo: ele é preciso para destruir esse RG no fim.

## Etapa 4 — Criar o ambiente (VNet, ACR, AKS, PostgreSQL, budget)

- [ ] 👤 **Preencher as variáveis:**
  ```bash
  cd ../envs/dev
  cp terraform.tfvars.example terraform.tfvars
  ```
  | Variável | Valor |
  |----------|-------|
  | `subscription_id` | o id anotado na Etapa 2 |
  | `location` | `brazilsouth` |
  | `acr_name` | o nome livre da Etapa 2 |
  | `budget_amount` | `150`, porque um mês ligado custa ~US$ 134 e o padrão (50) dispararia o alerta logo |
  | `budget_contact_emails` | seu e-mail, para os alertas de 50/80/100% |
- [ ] 👤 **Planejar e revisar:**
  ```bash
  terraform init -backend-config=backend.hcl
  terraform plan -out tf.plan
  ```
  O plano deve criar cerca de 15 recursos: RG, VNet, 2 subnets, zona DNS privada e link, ACR, AKS, 2 role assignments, PostgreSQL, banco, senha aleatória e budget. 🤖 Cole a saída aqui que eu reviso antes do apply.
- [ ] 👤 **Aplicar** (≈ 15 a 20 min; o PostgreSQL e o AKS são os mais demorados):
  ```bash
  terraform apply tf.plan
  terraform output
  ```

## Etapa 5 — Acessar o cluster

- [ ] 👤 Baixar as credenciais e ver o nó:
  ```bash
  az aks get-credentials -g rg-gymtracker-dev -n aks-gymtracker-dev
  kubectl get nodes                       # 1 nó Ready
  kubectl get pods -n app-routing-system  # NGINX do ingress Running
  kubectl get svc -n app-routing-system   # anote o EXTERNAL-IP do nginx
  ```
  O **EXTERNAL-IP** é o endereço público da API. Ele vale enquanto o cluster existir.

## Etapa 6 — Criar os Secrets da aplicação

- [ ] 👤 Criar a conexão com o banco e a credencial da API:
  ```bash
  cd ../../../..          # raiz do repositório
  ./infra/scripts/k8s-secrets.sh
  ```
  O script mostra **uma única vez** a senha do usuário `owner` da API. **Guarde-a num gerenciador de senhas.** Ela vai no app (Etapa 8) e nunca no git. Rodar o script de novo não troca a senha.

## Etapa 7 — Primeiro deploy do backend

- [ ] 👤 **Build da imagem no ACR e deploy no AKS** (≈ 5 a 8 min):
  ```bash
  ./infra/scripts/deploy.sh
  ```
  O script tenta construir a imagem no próprio ACR (`az acr build`). Em assinatura de avaliação esse recurso é bloqueado (`TasksOperationsNotAllowed`), e o script passa sozinho a usar o Docker local, com push para o ACR. Para escolher o caminho, use `BUILDER=docker` ou `BUILDER=acr`. Depois ele reduz o NGINX do ingress para 1 réplica, aplica os manifests, espera o rollout e mostra o ingress.
- [ ] 👤 **Verificar** (troque `<IP>` e `<senha>`):
  ```bash
  curl -s http://<IP>/actuator/health/readiness                       # {"status":"UP"}
  curl -s -u owner:<senha> http://<IP>/api/v1/exercises | head -c 300  # catálogo inicial
  ```
  O Swagger fica em `http://<IP>/swagger-ui.html`. 🤖 Se algo falhar, eu leio os logs:
  ```bash
  kubectl -n gymtracker logs deploy/gymtracker-backend
  kubectl -n gymtracker describe pod -l app=gymtracker-backend
  ```

## Etapa 8 — App Android usando a API na Azure

- [x] 🤖 **HTTP liberado para o IP da Azure no build debug.** O build gera o `network_security_config.xml` do debug com o `10.0.2.2`, o `localhost` e o host do `gymtracker.api.baseUrl`, se ele usar `http://`. O IP fica só no `local.properties`, fora do git.
- [ ] 👤 **Apontar o app para a nuvem** em `android/local.properties` (fora do git):
  ```properties
  gymtracker.api.baseUrl=http://<IP>/
  gymtracker.api.username=owner
  gymtracker.api.password=<senha da Etapa 6>
  ```
- [ ] 👤/🤖 Instalar no emulador ou no celular (`./gradlew :app:installDebug`) e testar o fluxo: catálogo → ficha → treino → histórico → dashboard. No celular funciona até pelo 4G, porque o IP é público.
- [ ] 👤 Para voltar a usar a API local, apague a linha `baseUrl` (o padrão é `http://10.0.2.2:8081/`) e volte a usuário e senha para `dev`.

> ⚠️ **Sem HTTPS, a senha da API viaja sem criptografia** (decisão do MVP). Use uma senha exclusiva desta API e evite redes Wi-Fi públicas. HTTPS com domínio está no backlog.

## Etapa 9 — Deploy pelo GitHub Actions (opcional)

O workflow [`deploy-dev.yml`](../.github/workflows/deploy-dev.yml) faz o mesmo que a Etapa 7, com um clique no GitHub. Configuração, uma vez só:

- [ ] 👤 **Criar a identidade e o login federado** (OIDC, sem segredo guardado). A identidade só pode ser usada por jobs do environment `dev` deste repositório:
  ```bash
  APP_ID=$(az ad app create --display-name gh-gymtracker-deploy --query appId -o tsv)
  az ad sp create --id $APP_ID
  az ad app federated-credential create --id $APP_ID --parameters '{
    "name": "github-env-dev", "issuer": "https://token.actions.githubusercontent.com",
    "subject": "repo:<usuario-github>/gym-tracker:environment:dev", "audiences": ["api://AzureADTokenExchange"] }'
  ```
- [ ] 👤 **Dar só as permissões necessárias:**
  ```bash
  ACR_ID=$(az acr show -n <acr_name> --query id -o tsv)
  AKS_ID=$(az aks show -g rg-gymtracker-dev -n aks-gymtracker-dev --query id -o tsv)
  az role assignment create --assignee $APP_ID --role Contributor --scope $ACR_ID   # az acr build: enviar o código e rodar a task, só neste ACR
  az role assignment create --assignee $APP_ID --role "Azure Kubernetes Service Cluster User Role" --scope $AKS_ID
  ```
- [ ] 👤 **Cadastrar no repositório** em *Settings → Secrets and variables → Actions*, mais o environment `dev`:
  - secrets: `AZURE_CLIENT_ID` (= `APP_ID`), `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID`;
  - variable: `ACR_NAME`.
- [ ] 👤 Rodar em *Actions → Deploy dev → Run workflow*. 🤖 Se falhar, eu leio o log com `gh run view --log-failed`.

## Etapa 10 — Operar no dia a dia e desligar

| Situação | Comando | Efeito |
|----------|---------|--------|
| Parar de usar por um tempo | `az aks stop -g rg-gymtracker-dev -n aks-gymtracker-dev` | O nó deixa de ser cobrado. Load Balancer e IPs continuam. |
| Voltar a usar | `az aks start -g rg-gymtracker-dev -n aks-gymtracker-dev` | ≈ 5 min. Confira se o EXTERNAL-IP mudou (Etapa 5). |
| Nova versão do backend | `./infra/scripts/deploy.sh` (ou o workflow) | Tag = commit atual. |
| Ver o gasto | Portal → *Gerenciamento de Custos* → *Análise de custo* | A Azure atualiza os números com algumas horas de atraso. |
| **Antes de o crédito vencer**, se não for converter a assinatura | `terraform -chdir=infra/terraform/envs/dev destroy` e depois `terraform -chdir=infra/terraform/bootstrap destroy -var subscription_id=<id>` | Apaga tudo, **inclusive o banco**. Exporte os dados antes, se quiser guardar. |

Se você converter a assinatura para pagamento por uso, o ambiente continua no ar. O custo passa a ser cobrado no cartão: ≈ R$ 789/mês no primeiro ano (ver [CUSTOS.md](CUSTOS.md)).

## Problemas comuns

| Sintoma | Causa provável | O que fazer |
|---------|----------------|-------------|
| `MissingSubscriptionRegistration` no apply | Provedor de recursos não registrado | Etapa 2, registrar provedores, e rodar o apply de novo. |
| `QuotaExceeded` / `ErrCode_InsufficientVCPUQuota` | Cota de vCPU baixa na conta de avaliação | Pedir aumento de cota, ou `location = "eastus2"` no tfvars (é mais barato, ver CUSTOS.md). |
| `The VM size of Standard_B2s is not allowed in your subscription` | Série B bloqueada para AKS na assinatura | Usar um tamanho liberado em `aks_node_vm_size`. O padrão já é `Standard_D2als_v7`. Para listar os tamanhos liberados: `az vm list-skus -l brazilsouth --resource-type virtualMachines --query "[?length(restrictions)==\`0\`].name" -o tsv`. |
| PostgreSQL: *location is restricted* | Região indisponível para a oferta da assinatura | Tentar `eastus2`. Hoje o módulo usa a mesma região para tudo. |
| `az acr build` recusado (`TasksOperationsNotAllowed`) | ACR Tasks bloqueado em crédito gratuito | O `deploy.sh` usa o Docker local automaticamente (Etapa 7). |
| Pod em `CrashLoopBackOff` | Secret errado ou banco inacessível | `kubectl -n gymtracker logs deploy/gymtracker-backend --previous`. |
| Pod `Pending` com `Insufficient cpu` | Os add-ons do AKS reservam ~1,7 das 1,9 vCPU do nó, e o NGINX do ingress vem com 2 réplicas de 500m | O `deploy.sh` já reduz o NGINX para 1 réplica, e o backend reserva só 100m. Para conferir: `kubectl describe node \| sed -n "/Allocated/,/memory/p"`. |
| App: *CLEARTEXT communication not permitted* | IP da Azure não liberado no network security config | Etapa 8, primeiro item. |
| API responde 503 em rajadas | Rate limit do ingress: 5 req/s por IP, burst de 25, 10 conexões simultâneas | Esperado para scanners. Se o app esbarrar nisso, ajustar as anotações `limit-*` em `infra/k8s/base/ingress.yaml` e aplicar com `kubectl apply -k infra/k8s/.deploy`. |
| App: 401 | Usuário/senha do `local.properties` diferentes do Secret | Ler o Secret: `kubectl -n gymtracker get secret gymtracker-api -o jsonpath='{.data.APP_SECURITY_PASSWORD}' \| base64 -d`. |
