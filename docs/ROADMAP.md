# Gym Tracker — Roadmap do MVP (faseado)

> Cada fase termina com a funcionalidade **implantada no AKS de dev** e testada.
> Referências: [ESPECIFICACAO.md](ESPECIFICACAO.md) · [INFRAESTRUTURA.md](INFRAESTRUTURA.md)

## Fase 0 — Fundação · 🟡 código pronto, falta provisionar no Azure

**Entregas**
- Repositório git, estrutura de pastas (`backend/`, `infra/`, `docs/`).
- Projeto Spring Boot: Actuator, Flyway, JPA, springdoc, tratamento de erros RFC 9457, segurança básica.
- `docker compose` local com PostgreSQL; Testcontainers configurado.
- Terraform: bootstrap do state + RG, VNet, ACR, AKS, PostgreSQL, budget.
- Dockerfile + manifests Kustomize; primeiro deploy de um `/actuator/health` no AKS.

**Pronto quando:** `terraform apply` sobe o ambiente do zero e a API responde healthcheck via ingress.

## Fase 1 — Catálogo de exercícios (F1) · ✅ concluída localmente (falta deploy no AKS)

- Migrations `user_account`, `exercise` + seed de usuário e exercícios básicos.
- CRUD + filtros + arquivamento; endpoints `/meta/*`.

**Pronto quando:** F1.1–F1.4 e F1.6 cobertos por testes de integração. (F1.5 é concluído na Fase 4.)

## Fase 2 — Planejamento de treinos (F2)

- Migrations `workout_plan`, `plan_exercise`.
- CRUD de fichas, itens, reordenação, duplicação.

**Pronto quando:** é possível montar fichas A/B/C completas pela API.

## Fase 3 — Registro de execução (F3)

- Migrations `workout_session`, `session_exercise`, `set_log`.
- Iniciar/finalizar/cancelar sessão, registrar séries, última carga, descanso planejado, observações.
- Detecção de PR no registro da série (`newRecords`) — reaproveitada na Fase 4.

**Pronto quando:** um treino completo pode ser executado de ponta a ponta pela API.
**Dependência:** decidir o front-end (Q1) antes ou durante esta fase.

## Fase 4 — Histórico e evolução (F4)

- Histórico paginado, detalhe de sessão, histórico por exercício, comparação, recordes.

**Pronto quando:** F4.1–F4.6 e F1.5 com testes sobre um dataset de exemplo de vários meses.

## Fase 5 — Dashboard e estatísticas (F5)

- Endpoints `/stats/*` com agregações SQL, filtros de período e fuso `America/Sao_Paulo`.

**Pronto quando:** F5.1–F5.5 respondem dentro do alvo de performance com dataset de ~5 anos.

## Pós-MVP (backlog)

- Front-end (se não entrar antes), autenticação real (Entra ID / OAuth2), multiusuário.
- Key Vault / Workload Identity, HTTPS com domínio, Container Insights.
- Tipos avançados de série (drop-set, bi-set), cardio, exportação CSV, unidades em lb.
