-- F1: catálogo de exercícios
CREATE TABLE exercise (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID         NOT NULL REFERENCES user_account (id),
    name          VARCHAR(120) NOT NULL,
    muscle_group  VARCHAR(30)  NOT NULL,
    equipment     VARCHAR(30)  NOT NULL,
    description   TEXT,
    instructions  TEXT,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ck_exercise_muscle_group CHECK (muscle_group IN (
        'PEITO', 'COSTAS', 'OMBROS', 'BICEPS', 'TRICEPS', 'ANTEBRACO', 'ABDOMEN',
        'QUADRICEPS', 'POSTERIORES', 'GLUTEOS', 'PANTURRILHAS', 'CORPO_INTEIRO', 'CARDIO')),
    CONSTRAINT ck_exercise_equipment CHECK (equipment IN (
        'BARRA', 'HALTER', 'MAQUINA', 'POLIA', 'PESO_CORPORAL', 'KETTLEBELL', 'ELASTICO', 'SMITH', 'OUTRO')),
    CONSTRAINT ck_exercise_name_not_blank CHECK (length(trim(name)) > 0)
);

-- Nome único por usuário, sem diferenciar maiúsculas/minúsculas (inclui arquivados).
CREATE UNIQUE INDEX ux_exercise_user_name ON exercise (user_id, lower(name));
CREATE INDEX ix_exercise_user_group ON exercise (user_id, muscle_group);
