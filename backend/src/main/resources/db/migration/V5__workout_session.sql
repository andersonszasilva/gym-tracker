-- F3: execução dos treinos (sessões, exercícios executados e séries)
CREATE TABLE workout_session (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES user_account (id),
    plan_id      UUID        REFERENCES workout_plan (id),          -- nulo = treino livre
    title        VARCHAR(60) NOT NULL,                              -- nome da ficha no início (cópia)
    status       VARCHAR(20) NOT NULL,
    started_at   TIMESTAMPTZ NOT NULL,
    finished_at  TIMESTAMPTZ,
    notes        TEXT,

    CONSTRAINT ck_workout_session_status CHECK (status IN ('IN_PROGRESS', 'FINISHED', 'CANCELLED')),
    CONSTRAINT ck_workout_session_finished CHECK (status <> 'FINISHED' OR finished_at IS NOT NULL),
    CONSTRAINT ck_workout_session_order CHECK (finished_at IS NULL OR finished_at >= started_at)
);

-- F3.2: no máximo uma sessão em andamento por usuário.
CREATE UNIQUE INDEX ux_workout_session_in_progress ON workout_session (user_id) WHERE status = 'IN_PROGRESS';
CREATE INDEX ix_workout_session_user_status_started ON workout_session (user_id, status, started_at);

CREATE TABLE session_exercise (
    id                UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id        UUID     NOT NULL REFERENCES workout_session (id) ON DELETE CASCADE,
    exercise_id       UUID     NOT NULL REFERENCES exercise (id),
    -- De onde veio; o item pode ser removido da ficha depois, por isso SET NULL.
    plan_exercise_id  UUID     REFERENCES plan_exercise (id) ON DELETE SET NULL,
    position          INT      NOT NULL,
    -- Alvos copiados da ficha no início da sessão (nulos no treino livre).
    target_sets       SMALLINT,
    target_reps_min   SMALLINT,
    target_reps_max   SMALLINT,
    rest_seconds      SMALLINT NOT NULL,
    plan_notes        TEXT,                                      -- observação do item da ficha
    notes             TEXT,                                      -- observação da execução (F3.7)

    CONSTRAINT ux_session_exercise_position UNIQUE (session_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_session_exercise_position CHECK (position >= 1),
    CONSTRAINT ck_session_exercise_rest CHECK (rest_seconds BETWEEN 0 AND 600)
);

CREATE INDEX ix_session_exercise_exercise ON session_exercise (exercise_id);

CREATE TABLE set_log (
    id                   UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    session_exercise_id  UUID          NOT NULL REFERENCES session_exercise (id) ON DELETE CASCADE,
    set_number           SMALLINT      NOT NULL,
    weight_kg            NUMERIC(6, 2) NOT NULL,
    reps                 SMALLINT      NOT NULL,
    warmup               BOOLEAN       NOT NULL DEFAULT FALSE,
    completed_at         TIMESTAMPTZ   NOT NULL,

    CONSTRAINT ux_set_log_number UNIQUE (session_exercise_id, set_number) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_set_log_number CHECK (set_number >= 1),
    CONSTRAINT ck_set_log_weight CHECK (weight_kg >= 0),
    CONSTRAINT ck_set_log_reps CHECK (reps BETWEEN 0 AND 100)
);

CREATE INDEX ix_set_log_session_exercise ON set_log (session_exercise_id);
