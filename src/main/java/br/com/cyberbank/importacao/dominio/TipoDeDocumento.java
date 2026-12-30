package br.com.cyberbank.importacao.dominio;

import java.util.List;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public enum TipoDeDocumento {

    BOLETO_CONDOMINIO_NEON,
    HOLERITE,
    OFX_CARTAO,
    OFX_CONTA;

    public static TipoDeDocumento exigido(TipoDeDocumento tipo) {
        if (tipo == null) {
            throw new ValidacaoException(List.of(
                    new ErroDeValidacao("tipo", "OBRIGATORIO", "Escolha o tipo do documento.")));
        }
        return tipo;
    }
}
