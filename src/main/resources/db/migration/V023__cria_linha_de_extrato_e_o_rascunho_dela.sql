CREATE TABLE linha_de_extrato (
    id           bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id  bigint       NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    conta_id     bigint       NOT NULL REFERENCES conta (id) ON DELETE CASCADE,
    chave        varchar(32)  NOT NULL,
    ignorada     boolean      NOT NULL DEFAULT false,
    criado_em    timestamptz  NOT NULL DEFAULT now(),

    CONSTRAINT uq_linha_de_extrato_chave UNIQUE (ambiente_id, chave),
    CONSTRAINT uq_linha_de_extrato_ambiente UNIQUE (id, ambiente_id),
    CONSTRAINT ck_linha_de_extrato_chave CHECK (chave ~ '^[0-9a-f]{32}$')
);

CREATE INDEX ix_linha_de_extrato_conta ON linha_de_extrato (conta_id);

CREATE TABLE linha_de_extrato_lancamento (
    id             bigint  GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id    bigint  NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    linha_id       bigint  NOT NULL,
    lancamento_id  bigint  NOT NULL REFERENCES lancamento (id) ON DELETE CASCADE,

    CONSTRAINT fk_linha_de_extrato_lancamento_linha FOREIGN KEY (linha_id, ambiente_id)
        REFERENCES linha_de_extrato (id, ambiente_id) ON DELETE CASCADE,
    CONSTRAINT uq_linha_de_extrato_lancamento UNIQUE (lancamento_id, ambiente_id)
);

CREATE INDEX ix_linha_de_extrato_lancamento_linha ON linha_de_extrato_lancamento (linha_id);

CREATE TABLE rascunho_de_extrato (
    id              bigint        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id     bigint        NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    conta_id        bigint        NOT NULL REFERENCES conta (id) ON DELETE CASCADE,
    chave           varchar(32)   NOT NULL,
    decisao         varchar(20),
    categoria_id    bigint,
    outra_conta_id  bigint        REFERENCES conta (id) ON DELETE CASCADE,
    descricao       varchar(200),
    atualizado_em   timestamptz   NOT NULL DEFAULT now(),

    CONSTRAINT uq_rascunho_de_extrato_chave UNIQUE (ambiente_id, chave),
    CONSTRAINT fk_rascunho_de_extrato_categoria FOREIGN KEY (categoria_id, ambiente_id)
        REFERENCES categoria (id, ambiente_id) ON DELETE SET NULL (categoria_id),
    CONSTRAINT ck_rascunho_de_extrato_chave CHECK (chave ~ '^[0-9a-f]{32}$'),
    CONSTRAINT ck_rascunho_de_extrato_decisao
        CHECK (decisao IN ('LANCAR', 'CASAR', 'TRANSFERIR', 'IGNORAR', 'ADIAR')),
    CONSTRAINT ck_rascunho_de_extrato_categoria
        CHECK (categoria_id IS NULL OR decisao = 'LANCAR'),
    CONSTRAINT ck_rascunho_de_extrato_outra_conta
        CHECK (((decisao = 'TRANSFERIR') IS TRUE) = (outra_conta_id IS NOT NULL))
);

CREATE INDEX ix_rascunho_de_extrato_conta ON rascunho_de_extrato (ambiente_id, conta_id);

ALTER TABLE linha_de_extrato ENABLE ROW LEVEL SECURITY;
ALTER TABLE linha_de_extrato FORCE  ROW LEVEL SECURITY;
CREATE POLICY linha_de_extrato_do_ambiente ON linha_de_extrato
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());

ALTER TABLE linha_de_extrato_lancamento ENABLE ROW LEVEL SECURITY;
ALTER TABLE linha_de_extrato_lancamento FORCE  ROW LEVEL SECURITY;
CREATE POLICY linha_de_extrato_lancamento_do_ambiente ON linha_de_extrato_lancamento
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());

ALTER TABLE rascunho_de_extrato ENABLE ROW LEVEL SECURITY;
ALTER TABLE rascunho_de_extrato FORCE  ROW LEVEL SECURITY;
CREATE POLICY rascunho_de_extrato_do_ambiente ON rascunho_de_extrato
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());
