-- Usuário da aplicação. No MVP existe um único registro (seed abaixo),
-- mas as tabelas de domínio referenciam user_account para permitir multiusuário depois.
CREATE TABLE user_account (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    username     VARCHAR(60)  NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO user_account (id, username, display_name)
VALUES ('00000000-0000-0000-0000-000000000001', 'owner', 'Owner');
