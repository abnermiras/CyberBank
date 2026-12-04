CREATE TABLE origem_de_importacao (
    id             bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id    bigint       NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    fonte          varchar(40)  NOT NULL,
    documento      varchar(64)  NOT NULL,
    linha          smallint     NOT NULL,
    lancamento_id  bigint       NOT NULL REFERENCES lancamento (id) ON DELETE CASCADE,
    criado_em      timestamptz  NOT NULL DEFAULT now(),

    CONSTRAINT uq_origem_de_importacao_linha UNIQUE (ambiente_id, fonte, documento, linha),
    CONSTRAINT uq_origem_de_importacao_lancamento UNIQUE (lancamento_id),

    CONSTRAINT ck_origem_de_importacao_fonte CHECK (fonte IN ('BOLETO_CONDOMINIO_NEON')),
    CONSTRAINT ck_origem_de_importacao_documento CHECK (documento ~ '^[0-9]+$'),
    CONSTRAINT ck_origem_de_importacao_linha CHECK (linha > 0)
);

ALTER TABLE origem_de_importacao ENABLE ROW LEVEL SECURITY;
ALTER TABLE origem_de_importacao FORCE  ROW LEVEL SECURITY;

CREATE POLICY origem_de_importacao_do_ambiente ON origem_de_importacao
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());
