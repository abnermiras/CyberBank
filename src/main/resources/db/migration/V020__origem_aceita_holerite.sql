ALTER TABLE origem_de_importacao DROP CONSTRAINT ck_origem_de_importacao_fonte;

ALTER TABLE origem_de_importacao ADD CONSTRAINT ck_origem_de_importacao_fonte
    CHECK (fonte IN ('BOLETO_CONDOMINIO_NEON', 'HOLERITE'));
