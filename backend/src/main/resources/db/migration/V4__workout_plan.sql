-- F2: fichas de treino e seus itens
CREATE TABLE workout_plan (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES user_account (id),
    name           VARCHAR(60) NOT NULL,
    description    TEXT,
    display_order  INT         NOT NULL DEFAULT 0,
    active         BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_workout_plan_name_not_blank CHECK (length(trim(name)) > 0)
);

-- Nome único só entre as fichas ativas: arquivar a "A" antiga libera o nome para uma nova "A".
CREATE UNIQUE INDEX ux_workout_plan_user_name_active ON workout_plan (user_id, lower(name)) WHERE active;
CREATE INDEX ix_workout_plan_user_order ON workout_plan (user_id, display_order);

CREATE TABLE plan_exercise (
    id            UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id       UUID     NOT NULL REFERENCES workout_plan (id) ON DELETE CASCADE,
    exercise_id   UUID     NOT NULL REFERENCES exercise (id),
    position      INT      NOT NULL,
    sets          SMALLINT NOT NULL,
    reps_min      SMALLINT NOT NULL,
    reps_max      SMALLINT NOT NULL,
    rest_seconds  SMALLINT NOT NULL,
    notes         TEXT,

    -- Verificada no commit: reordenar e remover trocam posições dentro da mesma transação.
    CONSTRAINT ux_plan_exercise_position UNIQUE (plan_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_plan_exercise_position CHECK (position >= 1),
    CONSTRAINT ck_plan_exercise_sets CHECK (sets BETWEEN 1 AND 20),
    CONSTRAINT ck_plan_exercise_reps CHECK (reps_min BETWEEN 1 AND 100 AND reps_max BETWEEN 1 AND 100
        AND reps_min <= reps_max),
    CONSTRAINT ck_plan_exercise_rest CHECK (rest_seconds BETWEEN 0 AND 600)
);

CREATE INDEX ix_plan_exercise_exercise ON plan_exercise (exercise_id);
