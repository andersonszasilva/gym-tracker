# Gym Tracker

Aplicação para planejar, registrar e acompanhar treinos de musculação.

- Especificação: [docs/ESPECIFICACAO.md](docs/ESPECIFICACAO.md)
- Infraestrutura Azure: [docs/INFRAESTRUTURA.md](docs/INFRAESTRUTURA.md)
- Roadmap: [docs/ROADMAP.md](docs/ROADMAP.md)

## Estrutura

| Pasta | Conteúdo |
|-------|----------|
| `backend/` | API REST: Java 25, Spring Boot 4.2, PostgreSQL, Flyway |
| `android/` | App Android: Kotlin, Jetpack Compose (a partir da Fase 0 do app) |
| `infra/terraform/` | Azure: RG, VNet, ACR, AKS, PostgreSQL Flexible Server, budget |
| `infra/k8s/` | Manifests Kustomize |
| `infra/scripts/` | Criação de Secrets e deploy |
| `.github/workflows/` | CI e deploy de dev |

## Rodando localmente

Requisitos: Java 25 e Docker.

```bash
cd backend
./gradlew bootRun       # sobe o PostgreSQL via compose.yaml (perfil local, porta 8081; usuário/senha da API: dev/dev)
# ou
./gradlew bootTestRun   # PostgreSQL efêmero via Testcontainers

./gradlew test          # testes de integração (precisa de Docker)
```

- Health: http://localhost:8081/actuator/health
- Swagger UI: http://localhost:8081/swagger-ui.html

## App Android no emulador

Requisitos: Android SDK (API 37.1) e o AVD `Medium_Phone_API_37.0`. Com a API rodando (`./gradlew bootRun` em `backend/`):

```bash
# Nesta máquina o emulador trava com a renderização Vulkan: use a GPU do host sem Vulkan.
$ANDROID_HOME/emulator/emulator -avd Medium_Phone_API_37.0 -gpu host -feature -Vulkan &

cd android
cp local.properties.example local.properties   # ajustar sdk.dir
./gradlew :app:installDebug
```

- O app em debug acessa a API em `http://10.0.2.2:8081/` (a máquina host vista pelo emulador).
- **Android 17:** no primeiro uso, o app pede a permissão de *dispositivos próximos / rede local* (`ACCESS_LOCAL_NETWORK`). Sem ela, as conexões com a API local terminam em timeout.
- Ícone de nuvem → *Status da conexão*: deve mostrar "Conectado".
- Se o emulador entrar em loop no boot (adb `offline`), a partição de dados pode ter sido corrompida por um boot interrompido: inicie uma vez com `-wipe-data`.

