
CREATE TABLE documento_importado (
    id                        bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id               bigint       NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    conta_id                  bigint       NOT NULL REFERENCES conta (id) ON DELETE CASCADE,
    fonte                     varchar(40)  NOT NULL,
    identidade                varchar(64),
    competencia               varchar(10),
    vencimento                date,
    perfil                    varchar(20),
    periodo_de                date,
    periodo_ate               date,
    conferido_por             varchar(10),
    total_centavos            bigint,
    saldo_inicial_centavos    bigint,
    saldo_final_centavos      bigint,
    rendimento_fora_centavos  bigint       NOT NULL DEFAULT 0,
    lido_em                   timestamptz  NOT NULL DEFAULT now(),

    CONSTRAINT uq_documento_importado_ambiente UNIQUE (id, ambiente_id),
    CONSTRAINT ck_documento_importado_fonte
        CHECK (fonte IN ('BOLETO_CONDOMINIO_NEON', 'HOLERITE', 'OFX_CARTAO', 'OFX_CONTA')),
    CONSTRAINT ck_documento_importado_identidade
        CHECK ((fonte IN ('BOLETO_CONDOMINIO_NEON', 'HOLERITE')) = (identidade IS NOT NULL)
            AND identidade ~ '^[0-9]+$'),
    CONSTRAINT ck_documento_importado_vencimento
        CHECK ((fonte = 'BOLETO_CONDOMINIO_NEON') = (vencimento IS NOT NULL)),
    CONSTRAINT ck_documento_importado_perfil
        CHECK ((fonte IN ('OFX_CARTAO', 'OFX_CONTA')) = (perfil IS NOT NULL)),
    CONSTRAINT ck_documento_importado_fatura
        CHECK ((fonte = 'OFX_CARTAO') = (total_centavos IS NOT NULL)
            AND (fonte = 'OFX_CARTAO') = (conferido_por IS NOT NULL)
            AND conferido_por IN ('ARQUIVO', 'USUARIO')),
    CONSTRAINT ck_documento_importado_extrato
        CHECK (fonte <> 'OFX_CONTA' OR (periodo_de IS NOT NULL AND periodo_ate IS NOT NULL))
);

CREATE UNIQUE INDEX uq_documento_importado_identidade
    ON documento_importado (ambiente_id, fonte, identidade) WHERE identidade IS NOT NULL;
CREATE UNIQUE INDEX uq_documento_importado_extrato
    ON documento_importado (ambiente_id, conta_id, periodo_de) WHERE fonte = 'OFX_CONTA';
CREATE INDEX ix_documento_importado_conta ON documento_importado (conta_id);

CREATE TABLE linha_importada (
    id              bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ambiente_id     bigint       NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    documento_id    bigint       NOT NULL,
    posicao         integer      NOT NULL,
    tipo            varchar(20)  NOT NULL,
    chave           varchar(32),
    codigo          varchar(20),
    data            date,
    descricao       text         NOT NULL,
    valor_centavos  bigint       NOT NULL,
    meio            varchar(10),
    parcela_numero  smallint,
    parcela_de      smallint,
    parcela_texto   text,
    compra          varchar(32),
    ignorada        boolean      NOT NULL DEFAULT false,

    CONSTRAINT fk_linha_importada_documento FOREIGN KEY (documento_id, ambiente_id)
        REFERENCES documento_importado (id, ambiente_id) ON DELETE CASCADE,
    CONSTRAINT uq_linha_importada_posicao UNIQUE (documento_id, posicao),
    CONSTRAINT ck_linha_importada_posicao CHECK (posicao > 0),
    CONSTRAINT ck_linha_importada_tipo
        CHECK (tipo IN ('ITEM', 'PAGAMENTO', 'PAGAMENTO_DE_FATURA', 'RENDIMENTO')),
    CONSTRAINT ck_linha_importada_chave
        CHECK (chave ~ '^[0-9a-f]{32}$' AND compra ~ '^[0-9a-f]{32}$'),
    CONSTRAINT ck_linha_importada_parcela
        CHECK ((parcela_numero IS NULL) = (parcela_de IS NULL)
            AND (parcela_numero IS NULL) = (compra IS NULL)),
    CONSTRAINT ck_linha_importada_ignorada CHECK (NOT ignorada OR chave IS NULL)
);

CREATE INDEX ix_linha_importada_chave
    ON linha_importada (ambiente_id, chave) WHERE chave IS NOT NULL;

ALTER TABLE documento_importado ENABLE ROW LEVEL SECURITY;
ALTER TABLE documento_importado FORCE  ROW LEVEL SECURITY;
CREATE POLICY documento_importado_do_ambiente ON documento_importado
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());

ALTER TABLE linha_importada ENABLE ROW LEVEL SECURITY;
ALTER TABLE linha_importada FORCE  ROW LEVEL SECURITY;
CREATE POLICY linha_importada_do_ambiente ON linha_importada
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());

ALTER TABLE origem_de_importacao ADD COLUMN casada boolean NOT NULL DEFAULT false;
ALTER TABLE linha_de_extrato ADD COLUMN casada boolean NOT NULL DEFAULT false;
