package br.com.cyberbank.importacao.dominio;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public final class ChavesDoPedido {

    private ChavesDoPedido() {
    }

    public static Set<String> validas(Long contaId, List<String> chaves, Enum<?> acao) {
        List<ErroDeValidacao> erros = new ArrayList<>();
        if (contaId == null) {
            erros.add(new ErroDeValidacao("contaId", "OBRIGATORIO", "Escolha a conta."));
        }
        if (acao == null) {
            erros.add(new ErroDeValidacao("acao", "OBRIGATORIO", "Escolha o que fazer."));
        }
        Set<String> validas = new LinkedHashSet<>();
        if (chaves == null || chaves.isEmpty()) {
            erros.add(new ErroDeValidacao("chaves", "OBRIGATORIO", "Marque ao menos uma linha."));
        } else {
            for (int i = 0; i < chaves.size(); i++) {
                String chave = chaves.get(i);
                if (chave == null || !chave.matches("^[0-9a-f]{32}$")) {
                    erros.add(new ErroDeValidacao("chaves[" + i + "]", "FORMATO",
                            "Chave inválida."));
                } else {
                    validas.add(chave);
                }
            }
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return validas;
    }
}
