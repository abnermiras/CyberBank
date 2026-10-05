ALTER TABLE vinculo ADD COLUMN emprestado_por bigint REFERENCES usuario (id);
ALTER TABLE vinculo NO FORCE ROW LEVEL SECURITY;
UPDATE vinculo SET emprestado_por = criado_por;
ALTER TABLE vinculo FORCE ROW LEVEL SECURITY;

CREATE TABLE oferta_de_cartao (
    id                 bigint       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    meio_id            bigint       NOT NULL,
    ambiente_origem_id bigint       NOT NULL REFERENCES ambiente (id) ON DELETE CASCADE,
    cartao             varchar(200) NOT NULL,
    email              varchar(255) NOT NULL,
    situacao           varchar(20)  NOT NULL,
    oferecida_por      bigint       NOT NULL REFERENCES usuario (id),
    criada_em          timestamptz  NOT NULL DEFAULT now(),
    respondida_em      timestamptz,

    CONSTRAINT fk_oferta_de_cartao_meio FOREIGN KEY (meio_id, ambiente_origem_id)
        REFERENCES meio (id, ambiente_id) ON DELETE CASCADE,
    CONSTRAINT ck_oferta_de_cartao_email_minusculo CHECK (email = lower(email)),
    CONSTRAINT ck_oferta_de_cartao_situacao
        CHECK (situacao IN ('PENDENTE', 'ACEITA', 'RECUSADA', 'CANCELADA')),
    CONSTRAINT ck_oferta_de_cartao_respondida
        CHECK ((situacao = 'PENDENTE') = (respondida_em IS NULL))
);

CREATE UNIQUE INDEX uq_oferta_de_cartao_pendente ON oferta_de_cartao (meio_id, email)
    WHERE situacao = 'PENDENTE';
CREATE INDEX ix_oferta_de_cartao_email_pendente ON oferta_de_cartao (email)
    WHERE situacao = 'PENDENTE';

ALTER TABLE oferta_de_cartao ENABLE ROW LEVEL SECURITY;
ALTER TABLE oferta_de_cartao FORCE  ROW LEVEL SECURITY;

CREATE POLICY oferta_de_cartao_visivel ON oferta_de_cartao FOR SELECT
    USING (
        ambiente_origem_id IN (
            SELECT a.ambiente_id FROM acesso a
            WHERE a.usuario_id = app_usuario_id() AND a.papel = 'DONO'
        )
        OR email = app_usuario_email()
    );
CREATE POLICY oferta_de_cartao_criada_pelo_dono ON oferta_de_cartao FOR INSERT
    WITH CHECK (
        oferecida_por = app_usuario_id()
        AND situacao = 'PENDENTE'
        AND ambiente_origem_id IN (
            SELECT a.ambiente_id FROM acesso a
            WHERE a.usuario_id = app_usuario_id() AND a.papel = 'DONO'
        )
    );
CREATE POLICY oferta_de_cartao_respondida ON oferta_de_cartao FOR UPDATE
    USING (
        situacao = 'PENDENTE'
        AND (
            ambiente_origem_id IN (
                SELECT a.ambiente_id FROM acesso a
                WHERE a.usuario_id = app_usuario_id() AND a.papel = 'DONO'
            )
            OR email = app_usuario_email()
        )
    )
    WITH CHECK (
        (
            situacao = 'CANCELADA'
            AND ambiente_origem_id IN (
                SELECT a.ambiente_id FROM acesso a
                WHERE a.usuario_id = app_usuario_id() AND a.papel = 'DONO'
            )
        )
        OR (situacao IN ('ACEITA', 'RECUSADA') AND email = app_usuario_email())
    );

DROP POLICY vinculo_criado_pelo_dono_da_origem ON vinculo;

CREATE POLICY vinculo_criado_pelo_dono_da_origem ON vinculo FOR INSERT
    WITH CHECK (
        criado_por = app_usuario_id()
        AND emprestado_por = app_usuario_id()
        AND ambiente_origem_id IN (
            SELECT a.ambiente_id FROM acesso a
            WHERE a.usuario_id = app_usuario_id() AND a.papel = 'DONO')
        AND ambiente_destino_id IN (
            SELECT a.ambiente_id FROM acesso a
            WHERE a.usuario_id = app_usuario_id() AND a.papel IN ('DONO', 'EDITOR'))
    );

CREATE POLICY vinculo_criado_por_quem_aceita_a_oferta ON vinculo FOR INSERT
    WITH CHECK (
        objeto = 'MEIO'
        AND criado_por = app_usuario_id()
        AND ambiente_destino_id IN (
            SELECT a.ambiente_id FROM acesso a
            WHERE a.usuario_id = app_usuario_id() AND a.papel IN ('DONO', 'EDITOR'))
        AND EXISTS (
            SELECT 1 FROM oferta_de_cartao o
            WHERE o.meio_id = vinculo.meio_id
              AND o.ambiente_origem_id = vinculo.ambiente_origem_id
              AND o.oferecida_por = vinculo.emprestado_por
              AND o.situacao = 'PENDENTE'
              AND o.email = app_usuario_email())
    );

CREATE POLICY vinculo_levado_por_quem_o_trouxe ON vinculo FOR DELETE
    USING (criado_por = app_usuario_id());

CREATE POLICY ambiente_visivel_a_quem_empresta_para_ele ON ambiente FOR SELECT
    USING (id IN (
        SELECT v.ambiente_destino_id FROM vinculo v
        WHERE v.ambiente_origem_id IN (
            SELECT a.ambiente_id FROM acesso a WHERE a.usuario_id = app_usuario_id())
    ));

CREATE POLICY ambiente_visivel_a_quem_recebe_oferta ON ambiente FOR SELECT
    USING (id IN (
        SELECT o.ambiente_origem_id FROM oferta_de_cartao o
        WHERE o.situacao = 'PENDENTE' AND o.email = app_usuario_email()
    ));

DROP POLICY conta_visivel ON conta;

CREATE POLICY conta_visivel ON conta FOR SELECT
    USING (
        ambiente_id = app_ambiente_id()
        OR EXISTS (
            SELECT 1 FROM vinculo v
            WHERE v.conta_id = conta.id AND v.ambiente_destino_id = app_ambiente_id()
        )
        OR EXISTS (
            SELECT 1 FROM vinculo v JOIN meio m ON m.id = v.meio_id
            WHERE m.conta_id = conta.id AND v.ambiente_destino_id = app_ambiente_id()
        )
    );

DROP POLICY fatura_do_ambiente ON fatura;

CREATE POLICY fatura_visivel ON fatura FOR SELECT
    USING (
        ambiente_id = app_ambiente_id()
        OR EXISTS (
            SELECT 1 FROM vinculo v JOIN meio m ON m.id = v.meio_id
            WHERE m.conta_id = fatura.conta_id AND v.ambiente_destino_id = app_ambiente_id()
        )
    );
CREATE POLICY fatura_inserida_no_ambiente ON fatura FOR INSERT
    WITH CHECK (
        ambiente_id = app_ambiente_id()
        OR (
            status = 'FUTURA'
            AND EXISTS (
                SELECT 1 FROM vinculo v JOIN meio m ON m.id = v.meio_id
                WHERE m.conta_id = fatura.conta_id
                  AND m.ambiente_id = fatura.ambiente_id
                  AND v.ambiente_destino_id = app_ambiente_id()
            )
        )
    );
CREATE POLICY fatura_alterada_no_ambiente ON fatura FOR UPDATE
    USING (ambiente_id = app_ambiente_id())
    WITH CHECK (ambiente_id = app_ambiente_id());
CREATE POLICY fatura_excluida_no_ambiente ON fatura FOR DELETE
    USING (ambiente_id = app_ambiente_id());

ALTER TABLE parcelamento DROP CONSTRAINT fk_parcelamento_conta;
ALTER TABLE parcelamento DROP CONSTRAINT fk_parcelamento_meio;
ALTER TABLE parcelamento ADD CONSTRAINT fk_parcelamento_conta
    FOREIGN KEY (conta_id) REFERENCES conta (id);
ALTER TABLE parcelamento ADD CONSTRAINT fk_parcelamento_meio
    FOREIGN KEY (meio_id) REFERENCES meio (id);

DO $$
BEGIN
    EXECUTE format(
        'CREATE POLICY lancamento_visivel_para_as_funcoes ON lancamento FOR SELECT TO %I USING (true)',
        current_user);
    EXECUTE format(
        'CREATE POLICY lancamento_liquidado_pelas_funcoes ON lancamento FOR UPDATE TO %I '
        || 'USING (situacao = ''PROVISIONADO'' AND fatura_id IS NOT NULL) '
        || 'WITH CHECK (situacao = ''REALIZADO'' AND fatura_id IS NOT NULL)',
        current_user);
END
$$;

CREATE FUNCTION totais_das_faturas(p_faturas bigint[])
    RETURNS TABLE (
        fatura_id         bigint,
        total_centavos    bigint,
        pago_centavos     bigint,
        rolado_centavos   bigint,
        agendado_centavos bigint,
        provisionados     bigint)
    LANGUAGE sql
    STABLE
    SECURITY DEFINER
    SET search_path = public, pg_temp
    AS $$
        WITH visiveis AS (
            SELECT f.id FROM fatura f WHERE f.id = ANY (p_faturas)
        ),
        dos_lancamentos AS (
            SELECT l.fatura_id AS id,
                   sum(CASE WHEN l.rolagem_de_fatura IS NOT NULL AND l.sentido = 'ENTRADA' THEN 0
                            WHEN l.sentido = 'ENTRADA' THEN -l.valor_centavos
                            ELSE l.valor_centavos END) AS total,
                   sum(CASE WHEN l.rolagem_de_fatura IS NOT NULL AND l.sentido = 'ENTRADA'
                            THEN l.valor_centavos ELSE 0 END) AS rolado,
                   count(*) FILTER (WHERE l.situacao = 'PROVISIONADO') AS provisionados
              FROM lancamento l
             WHERE l.fatura_id IN (SELECT id FROM visiveis)
             GROUP BY l.fatura_id
        ),
        dos_pagamentos AS (
            SELECT l.pagamento_de_fatura_id AS id,
                   sum(CASE WHEN l.situacao = 'REALIZADO' THEN l.valor_centavos ELSE 0 END) AS pago,
                   sum(CASE WHEN l.situacao = 'PREVISTO' THEN l.valor_centavos ELSE 0 END) AS agendado
              FROM lancamento l
             WHERE l.pagamento_de_fatura_id IN (SELECT id FROM visiveis)
             GROUP BY l.pagamento_de_fatura_id
        )
        SELECT v.id,
               coalesce(d.total, 0)::bigint,
               coalesce(p.pago, 0)::bigint,
               coalesce(d.rolado, 0)::bigint,
               coalesce(p.agendado, 0)::bigint,
               coalesce(d.provisionados, 0)::bigint
          FROM visiveis v
          LEFT JOIN dos_lancamentos d ON d.id = v.id
          LEFT JOIN dos_pagamentos p ON p.id = v.id
    $$;

CREATE FUNCTION saldo_do_contrato_de_cartao(p_conta bigint, p_ate date) RETURNS bigint
    LANGUAGE sql
    STABLE
    SECURITY DEFINER
    SET search_path = public, pg_temp
    AS $$
        SELECT coalesce(sum(CASE WHEN l.sentido = 'ENTRADA' THEN l.valor_centavos
                                 ELSE -l.valor_centavos END), 0)::bigint
          FROM lancamento l
         WHERE l.conta_id = p_conta
           AND l.situacao <> 'PREVISTO'
           AND l.data_efeito <= p_ate
           AND EXISTS (SELECT 1 FROM conta c WHERE c.id = p_conta AND c.tipo = 'CARTAO')
    $$;

CREATE FUNCTION liquidar_provisionados_da_fatura(p_fatura bigint) RETURNS integer
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = public, pg_temp
    AS $$
    DECLARE
        liquidados integer;
    BEGIN
        IF NOT EXISTS (
            SELECT 1
              FROM fatura f
              JOIN totais_das_faturas(ARRAY[p_fatura]) t ON t.fatura_id = f.id
             WHERE f.id = p_fatura
               AND f.status = 'FECHADA'
               AND t.total_centavos - t.pago_centavos - t.rolado_centavos <= 0
        ) THEN
            RETURN 0;
        END IF;

        UPDATE lancamento
           SET situacao = 'REALIZADO'
         WHERE fatura_id = p_fatura
           AND situacao = 'PROVISIONADO';
        GET DIAGNOSTICS liquidados = ROW_COUNT;
        RETURN liquidados;
    END
    $$;
