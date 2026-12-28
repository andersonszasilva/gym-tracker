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
./gradlew bootRun       # sobe o PostgreSQL via compose.yaml (perfil local; usuário/senha da API: dev/dev)
# ou
./gradlew bootTestRun   # PostgreSQL efêmero via Testcontainers

./gradlew test          # testes de integração (precisa de Docker)
```

- Health: http://localhost:8080/actuator/health
- Swagger UI: http://localhost:8080/swagger-ui.html
