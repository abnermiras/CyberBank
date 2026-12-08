ALTER TABLE origem_de_importacao DROP CONSTRAINT ck_origem_de_importacao_fonte;
ALTER TABLE origem_de_importacao ADD CONSTRAINT ck_origem_de_importacao_fonte
    CHECK (fonte IN ('BOLETO_CONDOMINIO_NEON', 'HOLERITE', 'OFX_CARTAO'));

ALTER TABLE origem_de_importacao DROP CONSTRAINT ck_origem_de_importacao_documento;
ALTER TABLE origem_de_importacao ADD CONSTRAINT ck_origem_de_importacao_documento
    CHECK ((fonte = 'OFX_CARTAO' AND documento ~ '^[0-9a-f]{32}$')
        OR (fonte <> 'OFX_CARTAO' AND documento ~ '^[0-9]+$'));

ALTER TABLE origem_de_importacao ADD COLUMN compra varchar(32);
ALTER TABLE origem_de_importacao ADD CONSTRAINT ck_origem_de_importacao_compra
    CHECK (compra IS NULL OR (fonte = 'OFX_CARTAO' AND compra ~ '^[0-9a-f]{32}$'));
CREATE INDEX ix_origem_de_importacao_compra
    ON origem_de_importacao (ambiente_id, compra) WHERE compra IS NOT NULL;

ALTER TABLE parcelamento ADD COLUMN primeira_parcela smallint NOT NULL DEFAULT 1;
ALTER TABLE parcelamento ADD CONSTRAINT ck_parcelamento_primeira_parcela
    CHECK (primeira_parcela >= 1 AND primeira_parcela <= parcelas);
