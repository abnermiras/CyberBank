ALTER TABLE origem_de_importacao ALTER COLUMN lancamento_id DROP NOT NULL;
ALTER TABLE origem_de_importacao ADD COLUMN ignorada boolean NOT NULL DEFAULT false;
ALTER TABLE origem_de_importacao ADD CONSTRAINT ck_origem_de_importacao_ignorada
    CHECK ((ignorada AND lancamento_id IS NULL AND fonte = 'OFX_CARTAO')
        OR (NOT ignorada AND lancamento_id IS NOT NULL));

CREATE TABLE rascunho_de_fatura_ofx (
    id                bigint        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id       bigint        NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    conta_id          bigint        NOT NULL REFERENCES conta (id) ON DELETE CASCADE,
    chave             varchar(32)   NOT NULL,
    categoria_id      bigint,
    ignorada          boolean       NOT NULL DEFAULT false,
    descricao         varchar(200),
    lancar_como_novo  boolean       NOT NULL DEFAULT false,
    atualizado_em     timestamptz   NOT NULL DEFAULT now(),

    CONSTRAINT uq_rascunho_de_fatura_ofx_chave UNIQUE (ambiente_id, chave),
    CONSTRAINT fk_rascunho_de_fatura_ofx_categoria FOREIGN KEY (categoria_id, ambiente_id)
        REFERENCES categoria (id, ambiente_id) ON DELETE SET NULL (categoria_id),
    CONSTRAINT ck_rascunho_de_fatura_ofx_chave CHECK (chave ~ '^[0-9a-f]{32}$'),
    CONSTRAINT ck_rascunho_de_fatura_ofx_ignorada CHECK (NOT (ignorada AND categoria_id IS NOT NULL))
);

CREATE INDEX ix_rascunho_de_fatura_ofx_conta ON rascunho_de_fatura_ofx (ambiente_id, conta_id);

ALTER TABLE rascunho_de_fatura_ofx ENABLE ROW LEVEL SECURITY;
ALTER TABLE rascunho_de_fatura_ofx FORCE  ROW LEVEL SECURITY;

CREATE POLICY rascunho_de_fatura_ofx_do_ambiente ON rascunho_de_fatura_ofx
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());
