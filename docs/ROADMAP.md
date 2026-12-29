# Gym Tracker — Roadmap do MVP (faseado)

> Cada fase tem duas frentes: **API** (Spring Boot) e **App** (Android). A fase termina quando a funcionalidade
> está testada nas duas frentes e o app a usa de ponta a ponta no **emulador Android contra a API local**.
> O deploy no AKS de dev acompanha as fases assim que o ambiente Azure for provisionado.
> Referências: [ESPECIFICACAO.md](ESPECIFICACAO.md) · [INFRAESTRUTURA.md](INFRAESTRUTURA.md)

| Fase | API | App Android |
|------|-----|-------------|
| 0 — Fundação | ✅ código pronto (falta provisionar no Azure) | ✅ concluída (validada no emulador) |
| 1 — Catálogo de exercícios | ✅ concluída | ✅ concluída (validada no emulador) |
| 2 — Planejamento de treinos | ✅ concluída | ✅ concluída (validada no emulador) |
| 3 — Registro de execução | ✅ concluída | ✅ concluída (validada no emulador) |
| 4 — Histórico e evolução | ✅ concluída | ✅ concluída (validada no emulador) |
| 5 — Dashboard e estatísticas | ✅ concluída | ✅ concluída (validada no emulador) |

## Fase 0 — Fundação

**API**
- Repositório git, estrutura de pastas (`backend/`, `android/`, `infra/`, `docs/`).
- Projeto Spring Boot: Actuator, Flyway, JPA, springdoc, tratamento de erros RFC 9457, segurança básica.
- `docker compose` local com PostgreSQL; Testcontainers configurado.
- Terraform: bootstrap do state + RG, VNet, ACR, AKS, PostgreSQL, budget.
- Dockerfile + manifests Kustomize; primeiro deploy de um `/actuator/health` no AKS. Passo a passo: [DEPLOY.md](DEPLOY.md).
- Perfil `local` passa a usar a **porta 8081** (a 8080 da máquina de desenvolvimento já está ocupada por outro projeto), que é o endereço fixo usado pelo app no emulador.

**App**
- Projeto em `android/`: Kotlin, Jetpack Compose (Material 3), Gradle com version catalog (ver [ESPECIFICACAO.md §10](ESPECIFICACAO.md#10-app-android)).
- Camada de rede: Retrofit + OkHttp + kotlinx.serialization, autenticação HTTP Basic por interceptor, leitura dos erros `problem+json`.
- Variantes de build: `debug` aponta para a API local (`http://10.0.2.2:8081/`) com HTTP liberado só nessa variante; a variante para o AKS de dev fica preparada para quando o ambiente existir.
- Navegação com barra inferior (Exercícios · Fichas · Treino · Histórico · Dashboard), com abas ainda vazias.
- Tela de status da conexão (chama `/actuator/health` e um endpoint autenticado).
- CI: job de build e testes unitários do app no GitHub Actions.

**Pronto quando:** `terraform apply` sobe o ambiente do zero e a API responde healthcheck via ingress; o app roda no emulador `Medium_Phone_API_37.0` e mostra "conectado" contra a API local.

## Fase 1 — Catálogo de exercícios (F1)

**API** ✅
- Migrations `user_account`, `exercise` + seed de usuário e exercícios básicos.
- CRUD + filtros + arquivamento/restauração; endpoints `/meta/*`.

**App** ✅
- Lista de exercícios com busca por nome, filtros por grupo muscular e equipamento, paginação infinita.
- Detalhe do exercício (descrição, instruções; o histórico entra na Fase 4).
- Formulário de criação e edição com validação, exibindo os erros por campo e o conflito de nome devolvidos pela API.
- Arquivar e restaurar (filtro "arquivados").

**Pronto quando:** F1.1–F1.4 e F1.6 cobertos por testes de integração (API) e o catálogo pode ser gerenciado inteiramente pelo app no emulador. (F1.5 é concluído na Fase 4.)

## Fase 2 — Planejamento de treinos (F2)

**API** ✅
- Migrations `workout_plan`, `plan_exercise`.
- CRUD de fichas, itens, reordenação, duplicação.

**App** ✅
- Lista de fichas (A, B, C...) e editor da ficha.
- Adicionar exercícios a partir do catálogo, editar séries, faixa de repetições e descanso.
- Reordenar itens arrastando; duplicar e arquivar ficha.

**Pronto quando:** é possível montar fichas A/B/C completas pelo app.

## Fase 3 — Registro de execução (F3)

**API** ✅
- Migrations `workout_session`, `session_exercise`, `set_log`.
- Iniciar/finalizar/cancelar sessão, registrar séries, última carga, descanso planejado, observações.
- Detecção de PR no registro da série (`newRecords`), reaproveitada na Fase 4.

**App** ✅
- Tela "Treino em andamento": iniciar a partir de uma ficha ou livre; exercícios na ordem da ficha.
- Registro rápido de séries (carga e repetições pré-preenchidas com a última carga utilizada), marcação de aquecimento.
- Cronômetro de descanso que inicia sozinho ao registrar a série, com notificação e vibração ao terminar, inclusive com o app em segundo plano.
- Observações por exercício e por sessão; aviso de recorde pessoal; finalizar ou cancelar.
- Ao abrir o app com uma sessão em andamento, voltar direto para ela.

**Pronto quando:** um treino completo pode ser executado de ponta a ponta pelo app no emulador.

## Fase 4 — Histórico e evolução (F4)

**API** ✅
- Histórico paginado, detalhe de sessão, histórico por exercício, comparação, recordes.

**App** ✅
- Lista de treinos anteriores e detalhe da sessão (séries, volume, duração).
- Histórico do exercício com gráfico de evolução (carga máxima e 1RM estimado) e lista de recordes.
- Comparação com a sessão anterior da mesma ficha.

**Pronto quando:** F4.1–F4.6 e F1.5 com testes sobre um dataset de exemplo de vários meses, visíveis no app.

## Fase 5 — Dashboard e estatísticas (F5)

**API** ✅
- Endpoints `/stats/*` com agregações SQL, filtros de período e fuso `America/Sao_Paulo`.
- Teste de performance com 5 anos de dados (p95 < 300 ms).

**App** ✅
- Dashboard com totais, frequência semanal/mensal, volume, evolução de cargas e distribuição por grupo muscular, com seletor de período.

**Pronto quando:** F5.1–F5.5 respondem dentro do alvo de performance com dataset de ~5 anos e o dashboard renderiza no app.

## Pós-MVP (backlog)

- Uso offline no app (cache local e sincronização), útil em academias com sinal ruim.
- Autenticação real (Entra ID / OAuth2), multiusuário; publicação na Play Store.
- Key Vault / Workload Identity, HTTPS com domínio, Container Insights.
- Tipos avançados de série (drop-set, bi-set), cardio, exportação CSV, unidades em lb.
