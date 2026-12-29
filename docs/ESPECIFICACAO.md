# Gym Tracker — Especificação Funcional e Técnica (MVP)

> Status: **v0.2: decisões da §9 aprovadas** · Ambiente alvo: **Development (Azure)**
> Documentos relacionados: [INFRAESTRUTURA.md](INFRAESTRUTURA.md) · [ROADMAP.md](ROADMAP.md)

## 1. Visão geral

O Gym Tracker é uma aplicação para planejar, registrar e acompanhar treinos de musculação.
O MVP é entregue em fases, sendo cada fase uma das 5 funcionalidades principais:

| # | Funcionalidade | Objetivo |
|---|----------------|----------|
| 1 | Catálogo de exercícios | Base de exercícios reutilizáveis |
| 2 | Planejamento de treinos | Fichas (A, B, C...) com séries, repetições e descanso |
| 3 | Registro de execução | Registrar o treino em andamento, série a série |
| 4 | Histórico e evolução | Consultar o passado, comparar cargas, recordes |
| 5 | Dashboard e estatísticas | Indicadores agregados de frequência e volume |

### 1.1 Premissas adotadas (aprovadas, ver §9)

- **API + app Android**: o MVP entrega uma API REST (Spring Boot) e um app Android nativo, construídos juntos em cada fase (ver §10).
- **Usuário único no MVP**, mas todas as tabelas de domínio já têm `user_id` para permitir multiusuário depois sem migração dolorosa.
- **Unidade de carga: kg**, com até 2 casas decimais (ex.: 22,50 kg).
- O **cronômetro de descanso roda no cliente**; o backend fornece o tempo de descanso planejado e grava os horários das séries.
- Recordes e estatísticas são **calculados em consulta** (sem tabelas pré-agregadas) enquanto o volume de dados for pequeno.

## 2. Glossário

| Termo | Definição |
|-------|-----------|
| **Exercício** | Movimento do catálogo (ex.: Supino reto com barra). |
| **Ficha / Plano** | Conjunto ordenado de exercícios planejados (ex.: "Treino A — Peito e Tríceps"). |
| **Item da ficha** | Um exercício dentro de uma ficha, com séries, repetições e descanso planejados. |
| **Sessão** | Uma execução real de treino, com início e fim. |
| **Série (set)** | Registro de uma série executada: carga × repetições. |
| **Volume** | Σ (carga × repetições) das séries válidas (exclui aquecimento). |
| **1RM estimado** | Carga máxima estimada para 1 repetição — fórmula de Epley: `carga × (1 + reps/30)`. |

## 3. Requisitos funcionais

### F1 — Cadastro e catálogo de exercícios

| ID | Requisito |
|----|-----------|
| F1.1 | Criar, editar, listar e consultar exercícios. |
| F1.2 | Campos: **nome** (obrigatório, único por usuário), **grupo muscular** (obrigatório), **equipamento** (obrigatório), **descrição** e **instruções** (opcionais). |
| F1.3 | Filtrar a listagem por grupo muscular, equipamento e busca textual no nome (sem diferenciar maiúsculas nem acentos: "triceps" encontra "Tríceps"). |
| F1.4 | Exercícios **nunca são excluídos fisicamente**: são arquivados (`active = false`) para preservar o histórico, e podem ser restaurados. Um nome arquivado continua reservado. |
| F1.5 | Histórico individual por exercício: lista das sessões em que o exercício foi executado com as séries realizadas (detalhado em F4). |
| F1.6 | Carga inicial (seed) com um catálogo básico de exercícios comuns. |

**Grupos musculares** (enum): `PEITO, COSTAS, OMBROS, BICEPS, TRICEPS, ANTEBRACO, ABDOMEN, QUADRICEPS, POSTERIORES, GLUTEOS, PANTURRILHAS, CORPO_INTEIRO, CARDIO`.

**Equipamentos** (enum): `BARRA, HALTER, MAQUINA, POLIA, PESO_CORPORAL, KETTLEBELL, ELASTICO, SMITH, OUTRO`.

> Enums em vez de tabelas: mais simples no MVP. Se for preciso permitir valores customizados, migrar para tabela.

### F2 — Planejamento de treinos

| ID | Requisito |
|----|-----------|
| F2.1 | Criar, editar, listar, arquivar e restaurar fichas. Campos: **nome** (ex.: "A", até 60 caracteres, único entre as fichas **ativas**), **descrição** (ex.: "Peito e Tríceps"), ordem de exibição (nova ficha vai para o final). |
| F2.2 | Adicionar e remover exercícios de uma ficha. Um mesmo exercício pode aparecer mais de uma vez na ficha. Exercício arquivado não pode ser adicionado; um item já existente continua na ficha e indica que o exercício foi arquivado. |
| F2.3 | Para cada item: **séries** (1–20), **repetições alvo** como faixa (`repsMin`–`repsMax`, ex.: 8–12; valores iguais = número fixo), **descanso em segundos** (0–600), observação opcional. |
| F2.4 | Reordenar itens da ficha (operação única que recebe a nova ordem completa). |
| F2.5 | Duplicar uma ficha (atalho útil para criar variações): copia descrição e itens, com o nome "X (cópia)", "X (cópia 2)"… |

### F3 — Registro de execução dos treinos

| ID | Requisito |
|----|-----------|
| F3.1 | **Iniciar** uma sessão a partir de uma ficha (copia os itens planejados como ponto de partida) ou uma sessão livre (sem ficha). |
| F3.2 | Só pode existir **uma sessão em andamento** por usuário por vez. |
| F3.3 | Registrar cada série: **carga (kg)**, **repetições**, flag de **aquecimento**, horário de conclusão. Editar e excluir séries enquanto a sessão está em andamento. |
| F3.4 | Adicionar, remover ou trocar exercícios durante a sessão (o treino real pode divergir do plano). |
| F3.5 | **Última carga utilizada**: ao abrir um exercício na sessão, a API retorna as séries da última sessão finalizada em que ele foi executado. |
| F3.6 | **Cronômetro de descanso**: a API retorna `restSeconds` planejado por exercício; o cliente controla a contagem. O backend grava `completedAt` de cada série (permite medir descanso real depois). |
| F3.7 | Observações por exercício da sessão e por sessão. |
| F3.8 | **Finalizar** a sessão (grava `finishedAt`, duração) ou **cancelar** (descarta das estatísticas). |
| F3.9 | Sessão finalizada pode ser corrigida (editar séries), mas não reaberta. |

Detalhes definidos na implementação:
- Ao iniciar pela ficha, cada exercício da sessão guarda uma **cópia** dos alvos (séries, faixa de reps), do descanso e da observação da ficha (`planNotes`); exercícios adicionados na sessão ou sessões livres não têm alvo. Sessão livre recebe o título "Treino livre".
- Não dá para iniciar a partir de ficha arquivada (`plan-archived`) nem com outra sessão em andamento (`session-in-progress`).
- Só se troca o exercício de um item **sem séries** (`exercise-has-sets`); exercício arquivado não pode ser adicionado (`exercise-archived`).
- Finalizar exige ao menos uma série (`session-empty`); sessão vazia deve ser cancelada. Sessão cancelada não aceita alterações (`session-cancelled`); finalizar/cancelar e adicionar/remover exercícios exigem sessão em andamento (`session-not-in-progress`).
- `warmup` é opcional no registro de série (ausente = `false`). Carga 0–999,99 kg com até 2 casas; reps 0–100 (0 = série falhada; carga 0 = peso corporal).
- O detalhe da sessão já traz, por exercício, a última execução (`previous`), ignorando sessões em que o exercício entrou mas ficou sem séries.
- Recordes (`newRecords`) só são calculados com a sessão em andamento e quando o exercício já tem histórico; aquecimento e séries de 0 reps não geram recorde; séries anteriores da mesma sessão entram na comparação. Recordes de carga, 1RM e volume exigem carga > 0.

### F4 — Histórico e evolução

| ID | Requisito |
|----|-----------|
| F4.1 | Listar sessões finalizadas, paginado, filtrando por período e ficha. |
| F4.2 | Detalhe de uma sessão: exercícios, séries, volume total e duração. |
| F4.3 | Histórico por exercício: série temporal com, por sessão, **carga máxima**, **melhor 1RM estimado**, **volume** e **total de repetições**. |
| F4.4 | **Comparar cargas**: para um exercício, comparar a sessão atual/escolhida com a anterior (delta de carga máxima e de volume). |
| F4.5 | **Volume total** por sessão e por período. |
| F4.6 | **Recordes pessoais (PR)** por exercício: maior carga, maior 1RM estimado, maior volume em uma sessão, maior número de repetições com uma mesma carga. Indicar quando uma série recém-registrada bate um PR. |

Detalhes definidos na implementação:
- Datas `from`/`to` são dias (`aaaa-mm-dd`, inclusive) no fuso `America/Sao_Paulo`. O histórico de treinos filtra pela data de início; o do exercício, pela de término.
- O histórico do exercício traz só treinos finalizados em que ele teve séries, em ordem cronológica. Carga máxima e 1RM ignoram aquecimento e séries de 0 repetições; volume e total de repetições ignoram aquecimento.
- Recordes: em caso de empate vale a primeira vez em que a marca foi atingida. Carga, 1RM e reps por carga consideram só séries com repetições; "reps por carga" traz uma marca por carga distinta, da maior para a menor.
- Comparação (F4.4): a sessão anterior é a última finalizada **da mesma ficha** iniciada antes desta; treino livre não tem comparação. Exercícios são casados pelo exercício (várias ocorrências somam), e `missing` lista os feitos na anterior e não nesta.
- No detalhe de um treino passado, a "última vez" de cada exercício considera só treinos anteriores a ele.
- F4.5: o volume por sessão está no histórico; o volume por período (semana/mês) vem em `/stats/volume` (Fase 5).

### F5 — Dashboard e estatísticas

| ID | Requisito |
|----|-----------|
| F5.1 | Quantidade de treinos realizados (total e no período). |
| F5.2 | Frequência **semanal** e **mensal** (treinos por semana ISO / por mês). |
| F5.3 | Volume de treinamento por semana/mês. |
| F5.4 | Evolução de cargas dos exercícios principais (top N mais executados ou selecionados). |
| F5.5 | Distribuição por grupo muscular (nº de séries válidas e volume por grupo no período). |

Todos os indicadores aceitam `from`/`to` (padrão: últimos 90 dias) e consideram apenas sessões `FINISHED` e séries que não são de aquecimento.

Detalhes definidos na implementação:
- Períodos são dias inclusivos no fuso `America/Sao_Paulo`; sem `from`/`to` valem os últimos 90 dias (até hoje). Intervalo máximo de 10 anos; `from` depois de `to` → 400.
- Cada treino conta no dia local em que começou (um treino de domingo às 22h30 é do domingo, mesmo já sendo segunda em UTC).
- Frequência e volume devolvem o mesmo formato (`granularity`, `from`, `to`, `points[]` com `periodStart`, `sessions`, `sets`, `volumeKg`). Semanas são ISO (começam na segunda) e meses começam no dia 1; o primeiro ponto é o período que contém `from`, e períodos sem treino vêm com zero, para o gráfico não pular buracos.
- `summary` traz `sessions` (no período) e `totalSessions` (todos os finalizados), `activeDays`, `sets`, `reps`, `volumeKg` e `averageDurationSeconds`.
- Grupos musculares: só grupos com séries válidas no período, por nº de séries e depois volume.
- Evolução (F5.4): sem `exerciseIds`, vêm os `limit` exercícios (padrão 3, máx. 5) feitos em mais treinos no período, desempate por nome; com `exerciseIds`, até 5 ids (inexistente → 404). Um ponto por treino: carga máxima e melhor 1RM estimado (Epley), só séries com repetições.
- Performance medida com 5 anos de dados (~1.000 treinos, 25 mil séries): p95 entre 60 e 120 ms por endpoint, dentro do alvo de 300 ms.

## 4. Requisitos não funcionais

| Categoria | Requisito |
|-----------|-----------|
| Stack | Java 25 (LTS) · Spring Boot 4.2 · Gradle (Kotlin DSL) · Spring Data JPA · Flyway · PostgreSQL 16 |
| API | REST/JSON, versionada em `/api/v1`, documentada com OpenAPI (springdoc) |
| Validação | Bean Validation; erros no formato RFC 9457 (`application/problem+json`) |
| Datas | `TIMESTAMPTZ` no banco, ISO-8601 em UTC na API; agregações por semana/mês no fuso `America/Sao_Paulo` |
| Observabilidade | Spring Boot Actuator (`/actuator/health/liveness`, `/readiness`), logs JSON em stdout |
| Segurança (dev) | HTTP Basic, usuário único, credencial em Secret do Kubernetes; `/actuator/health/**` e OpenAPI públicos |
| Testes | Unitários (JUnit 5) + integração com Testcontainers (PostgreSQL real) |
| Performance | Alvo dev: p95 < 300 ms nas consultas de dashboard com até ~5 anos de dados de um usuário |
| Empacotamento | Imagem OCI (Dockerfile multi-stage ou Buildpacks), usuário não-root |

## 5. Modelo de dados

```
user_account 1───* exercise
user_account 1───* workout_plan 1───* plan_exercise *───1 exercise
user_account 1───* workout_session 1───* session_exercise 1───* set_log
                         │                    │
                         └──0..1 workout_plan └──*───1 exercise
```

### Tabelas

**user_account** — `id UUID PK`, `username` único, `display_name`, `created_at`.
> No MVP existe um único registro (seed).

**exercise**
| Coluna | Tipo | Regra |
|--------|------|-------|
| id | UUID | PK |
| user_id | UUID | FK, NOT NULL |
| name | VARCHAR(120) | NOT NULL, único por (user_id, lower(name)) |
| muscle_group | VARCHAR(30) | NOT NULL (enum) |
| equipment | VARCHAR(30) | NOT NULL (enum) |
| description | TEXT | |
| instructions | TEXT | |
| active | BOOLEAN | default true |
| created_at / updated_at | TIMESTAMPTZ | |

**workout_plan** — `id`, `user_id`, `name VARCHAR(60)`, `description`, `display_order INT`, `active`, `created_at`, `updated_at`.

**plan_exercise**
| Coluna | Tipo | Regra |
|--------|------|-------|
| id | UUID | PK |
| plan_id | UUID | FK → workout_plan, ON DELETE CASCADE |
| exercise_id | UUID | FK → exercise |
| position | INT | NOT NULL, único por plan_id (deferrable, para reordenar) |
| sets | SMALLINT | 1–20 |
| reps_min / reps_max | SMALLINT | 1–100, reps_min ≤ reps_max |
| rest_seconds | SMALLINT | 0–600 |
| notes | TEXT | |

**workout_session**
| Coluna | Tipo | Regra |
|--------|------|-------|
| id | UUID | PK |
| user_id | UUID | FK |
| plan_id | UUID | FK nullable (sessão livre) |
| status | VARCHAR(20) | `IN_PROGRESS`, `FINISHED`, `CANCELLED` |
| started_at | TIMESTAMPTZ | NOT NULL |
| finished_at | TIMESTAMPTZ | obrigatório se FINISHED |
| notes | TEXT | |

Índice parcial único `(user_id) WHERE status = 'IN_PROGRESS'` garante F3.2.

**session_exercise** — `id`, `session_id` (FK, cascade), `exercise_id`, `plan_exercise_id` (nullable, rastreia de onde veio), `position`, `rest_seconds` (copiado do plano, editável), `notes`.

**set_log**
| Coluna | Tipo | Regra |
|--------|------|-------|
| id | UUID | PK |
| session_exercise_id | UUID | FK, cascade |
| set_number | SMALLINT | ≥ 1 |
| weight_kg | NUMERIC(6,2) | ≥ 0 (0 = peso corporal) |
| reps | SMALLINT | 0–100 |
| warmup | BOOLEAN | default false |
| completed_at | TIMESTAMPTZ | NOT NULL |

**Índices para histórico/dashboard:** `workout_session(user_id, status, started_at)`, `session_exercise(exercise_id)`, `set_log(session_exercise_id)`.

## 6. API REST (v1)

Base: `/api/v1`. Listagens paginadas com `page`, `size`, `sort`.

### Exercícios (F1)
| Método | Rota | Descrição |
|--------|------|-----------|
| GET | `/exercises?muscleGroup=&equipment=&q=&active=` | Listar/filtrar. `active`: `true` (padrão), `false` ou `all` |
| POST | `/exercises` | Criar |
| GET | `/exercises/{id}` | Detalhe |
| PUT | `/exercises/{id}` | Atualizar |
| DELETE | `/exercises/{id}` | Arquivar (soft delete) |
| POST | `/exercises/{id}/restore` | Restaurar um arquivado |
| GET | `/exercises/{id}/history?from=&to=` | Histórico por sessão (F1.5 / F4.3) |
| GET | `/exercises/{id}/last-performance` | Séries da última sessão finalizada (F3.5) |
| GET | `/exercises/{id}/records` | Recordes pessoais (F4.6) |
| GET | `/meta/muscle-groups`, `/meta/equipment` | Valores dos enums |

### Fichas (F2)
| Método | Rota | Descrição |
|--------|------|-----------|
| GET / POST | `/plans?active=` | Listar (ordem de exibição, com resumo: nº de itens e grupos musculares) / criar. `active`: `true` (padrão), `false` ou `all` |
| GET / PUT / DELETE | `/plans/{id}` | Detalhe (com itens) / atualizar / arquivar |
| POST | `/plans/{id}/exercises` | Adicionar item |
| PUT / DELETE | `/plans/{id}/exercises/{itemId}` | Editar / remover item |
| PUT | `/plans/{id}/exercises/order` | Reordenar — body: `[itemId, ...]` |
| POST | `/plans/{id}/duplicate` | Duplicar ficha |
| POST | `/plans/{id}/restore` | Restaurar ficha arquivada |

As operações nos itens devolvem a ficha completa, já na nova ordem. Erros específicos: `plan-name-taken` (409), `exercise-archived` (409) e `errors.repsMax` (400) quando `repsMin > repsMax`.

### Sessões (F3)
| Método | Rota | Descrição |
|--------|------|-----------|
| POST | `/sessions` | Iniciar — body: `{ "planId": "..." }` ou `{}`; 409 se já houver sessão ativa |
| GET | `/sessions/current` | Sessão em andamento (204 se nenhuma) |
| GET | `/sessions/{id}` | Detalhe com exercícios, séries, volume |
| PATCH | `/sessions/{id}` | Atualizar observações |
| POST | `/sessions/{id}/finish` | Finalizar |
| POST | `/sessions/{id}/cancel` | Cancelar |
| POST | `/sessions/{id}/exercises` | Adicionar exercício |
| PATCH / DELETE | `/sessions/{id}/exercises/{seId}` | Notas, descanso / remover |
| POST | `/sessions/{id}/exercises/{seId}/sets` | Registrar série → resposta inclui `newRecords[]` |
| PUT / DELETE | `/sessions/{id}/exercises/{seId}/sets/{setId}` | Editar / excluir série |

### Histórico e dashboard (F4/F5)
| Método | Rota | Descrição |
|--------|------|-----------|
| GET | `/sessions?status=FINISHED&from=&to=&planId=&page=&size=` | Histórico paginado (mais recentes primeiro) |
| GET | `/sessions/{id}/comparison` | Comparação com a sessão anterior da mesma ficha (F4.4) |
| GET | `/stats/summary?from=&to=` | Totais: treinos, volume, séries, duração média |
| GET | `/stats/frequency?granularity=WEEK\|MONTH&from=&to=` | Treinos por período |
| GET | `/stats/volume?granularity=WEEK\|MONTH&from=&to=` | Volume por período |
| GET | `/stats/muscle-groups?from=&to=` | Séries e volume por grupo muscular |
| GET | `/stats/progression?exerciseIds=&limit=&from=&to=` | Evolução de carga/1RM por exercício (padrão: top 3 do período) |

### Exemplo — registrar série
```http
POST /api/v1/sessions/7c1.../exercises/a90.../sets
{ "weightKg": 80.0, "reps": 8, "warmup": false }

201 Created
{
  "id": "f3e...", "setNumber": 3, "weightKg": 80.0, "reps": 8, "warmup": false,
  "completedAt": "2026-12-28T11:42:10Z",
  "restSeconds": 90,
  "newRecords": ["MAX_WEIGHT", "MAX_ESTIMATED_1RM"]
}
```

## 7. Regras de negócio

1. Volume, recordes e estatísticas **ignoram** séries de aquecimento e sessões `CANCELLED` / `IN_PROGRESS`.
2. Recordes de uma série são avaliados contra o histórico **excluindo a sessão atual**, para não "comparar consigo mesmo".
3. Arquivar um exercício o remove do catálogo de seleção, mas ele continua aparecendo no histórico.
4. Alterar uma ficha **não altera** sessões já realizadas (a sessão copia os parâmetros no início).
5. Sessão `IN_PROGRESS` há mais de 12h é sinalizada na API (`stale: true`) para o cliente sugerir finalizar ou cancelar.
6. Arquivar uma ficha libera o nome para uma nova ficha; restaurar a antiga falha com `plan-name-taken` se o nome estiver em uso.

## 8. Arquitetura da aplicação

```
gym-tracker/
├── backend/                 # Spring Boot (Gradle, Kotlin DSL)
│   └── src/main/java/.../gymtracker/
│       ├── exercise/        # pacote por funcionalidade (controller, service, repository, dto)
│       ├── plan/
│       ├── session/
│       ├── history/
│       ├── stats/
│       └── shared/          # erros, auditoria, config de segurança
├── android/                 # app Android (ver §10)
├── infra/
│   ├── terraform/           # ver INFRAESTRUTURA.md
│   └── k8s/                 # manifests (ou Helm/Kustomize)
└── docs/
```

Organização **por funcionalidade** (package-by-feature) para alinhar com as fases do roadmap.
Consultas de estatística em SQL nativo/JPQL com projeções (agregações no banco, não em memória).

## 9. Decisões (aprovadas em 2026-12-28)

| # | Tema | Decisão |
|---|------|---------|
| D1 | Front-end | App **Android nativo** (Kotlin + Jetpack Compose), construído junto com a API em cada fase e testado no emulador contra a API local. *(revisada em 2026-12-28; antes: API-first com front-end a decidir)* |
| D2 | Usuários e login | Usuário único com HTTP Basic no dev. OAuth2/Entra ID e multiusuário ficam para o pós-MVP. |
| D3 | Build | Gradle (Kotlin DSL) |
| D4 | CI/CD | GitHub Actions com login OIDC no Azure |
| D5 | HTTPS e domínio | Não no início: o acesso é pelo IP público do ingress |
| D6 | Unidade de carga | Só kg no MVP |
| D7 | Tipos especiais de série (drop-set, bi-set, isometria, cardio) | Fora do MVP |

## 10. App Android

### 10.1 Stack

| Item | Escolha |
|------|---------|
| Linguagem / UI | Kotlin · Jetpack Compose · Material 3 |
| SDK | `compileSdk`/`targetSdk` 37 · `minSdk` 26 (Android 8.0) |
| Arquitetura | MVVM: tela (Compose) → `ViewModel` (`StateFlow` de estado da tela) → repositório → API |
| Injeção de dependência | Hilt |
| Navegação | Navigation Compose, com rotas tipadas |
| Rede | Retrofit + OkHttp + kotlinx.serialization |
| Gráficos (Fases 4 e 5) | Vico |
| Testes | JUnit + Turbine (ViewModels), MockWebServer (repositórios), Compose UI Test (fluxos principais) |
| Build | Gradle (Kotlin DSL) com version catalog (`gradle/libs.versions.toml`) |

Organização por funcionalidade, espelhando o backend:

```
android/app/src/main/java/dev/gymtracker/app/
├── core/        # rede, autenticação, tema, componentes de UI comuns, tratamento de erros
├── exercise/    # F1
├── plan/        # F2
├── session/     # F3
├── history/     # F4
└── dashboard/   # F5
```

### 10.2 Comunicação com a API

| Variante | Base URL | Uso |
|----------|----------|-----|
| `debug` | `http://10.0.2.2:8081/` | Emulador → API rodando na máquina (`./gradlew bootRun`). `10.0.2.2` é o endereço do host visto de dentro do emulador. |
| `dev` (quando o Azure existir) | `http://<IP do ingress>/` | Emulador ou aparelho → AKS de dev |

- **Permissão de rede local (Android 17+)**: com `targetSdk` 37, acessar IPs privados como `10.0.2.2` exige a permissão de runtime `ACCESS_LOCAL_NETWORK`. Sem ela, os pacotes são descartados e a conexão termina em timeout. A variante `debug` declara a permissão e a pede ao abrir o app; a variante para o AKS, que usa IP público, não precisa dela.
- **HTTP sem TLS** é liberado apenas na variante `debug`, via `network_security_config` restrita a `10.0.2.2` e `localhost`. As demais variantes exigem HTTPS assim que houver domínio (decisão D5).
- **Credenciais** (HTTP Basic, decisão D2): no `debug`, `dev`/`dev` (perfil `local` da API) definidas em `local.properties`, que não vai para o git; enviadas por um interceptor do OkHttp. No `dev`, a credencial gerada pelo `k8s-secrets.sh`.
- **Erros**: respostas `application/problem+json` são convertidas em um tipo de erro único do app. Erros por campo (`errors`) aparecem no formulário; conflitos (`code`, ex.: `exercise-name-taken`) viram mensagens específicas; falha de rede mostra "sem conexão com o servidor" com opção de tentar de novo.
- **Alternativa**: `adb reverse tcp:8081 tcp:8081` permite usar `http://localhost:8081/` também em um aparelho físico ligado por USB.

### 10.3 Telas por fase

| Fase | Telas |
|------|-------|
| 0 | Esqueleto com barra inferior (Exercícios · Fichas · Treino · Histórico · Dashboard) e status da conexão |
| 1 | Lista com busca e filtros · detalhe · criar/editar · arquivar/restaurar |
| 2 | Lista de fichas · editor de ficha (adicionar do catálogo, séries/reps/descanso, reordenar arrastando) |
| 3 | Treino em andamento · registro de série com última carga pré-preenchida · cronômetro de descanso com notificação · finalizar/cancelar |
| 4 | Histórico de treinos · detalhe da sessão · evolução e recordes por exercício · comparação |
| 5 | Dashboard com seletor de período |

### 10.4 Requisitos específicos do app

| ID | Requisito |
|----|-----------|
| A1 | O cronômetro de descanso continua contando com o app em segundo plano ou a tela desligada, e avisa por notificação e vibração ao terminar. |
| A2 | Ao abrir o app com uma sessão `IN_PROGRESS`, ele leva direto ao treino em andamento. |
| A3 | Registrar uma série exige no máximo 2 toques quando carga e repetições são as mesmas da última vez. |
| A4 | Tema claro e escuro, seguindo o sistema. |
| A5 | Textos em português (pt-BR); números de carga com vírgula decimal. |
| A6 | Sem uso offline no MVP: sem conexão, as telas mostram o erro e permitem tentar de novo (offline fica no backlog). |

