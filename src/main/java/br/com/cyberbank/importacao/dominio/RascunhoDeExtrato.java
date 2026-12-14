package br.com.cyberbank.importacao.dominio;

import java.util.List;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record RascunhoDeExtrato(String chave, DecisaoDoExtrato decisao, Long categoriaId,
                                Long outraContaId, String descricao) {

    private static final int TAMANHO_DA_DESCRICAO = 200;

    public enum Acao {
        CLASSIFICAR,
        LANCAR_COMO_NOVO,
        CASAR,
        TRANSFERIR,
        IGNORAR,
        ADIAR,
        LIMPAR,
        DESCREVER
    }

    public static RascunhoDeExtrato vazio(String chave) {
        return new RascunhoDeExtrato(chave, null, null, null, null);
    }

    public RascunhoDeExtrato aplicando(Acao acao, Long novaCategoriaId, Long novaOutraContaId,
            String novaDescricao) {
        return switch (acao) {
            case CLASSIFICAR -> decidida(DecisaoDoExtrato.LANCAR,
                    exigido(novaCategoriaId, "categoriaId", "Escolha a categoria."), null);
            case LANCAR_COMO_NOVO -> decidida(DecisaoDoExtrato.LANCAR, null, null);
            case CASAR -> decidida(DecisaoDoExtrato.CASAR, null, null);
            case TRANSFERIR -> decidida(DecisaoDoExtrato.TRANSFERIR, null,
                    exigido(novaOutraContaId, "outraContaId", "Escolha a outra conta."));
            case IGNORAR -> decidida(DecisaoDoExtrato.IGNORAR, null, null);
            case ADIAR -> decidida(DecisaoDoExtrato.ADIAR, null, null);
            case LIMPAR -> decidida(null, null, null);
            case DESCREVER -> new RascunhoDeExtrato(chave, decisao, categoriaId, outraContaId,
                    descricaoValida(novaDescricao));
        };
    }

    public boolean semEscolha() {
        return decisao == null && descricao == null;
    }

    private RascunhoDeExtrato decidida(DecisaoDoExtrato nova, Long categoria, Long outraConta) {
        return new RascunhoDeExtrato(chave, nova, categoria, outraConta, descricao);
    }

    private static Long exigido(Long valor, String campo, String mensagem) {
        if (valor == null) {
            throw new ValidacaoException(List.of(
                    new ErroDeValidacao(campo, "OBRIGATORIO", mensagem)));
        }
        return valor;
    }

    private static String descricaoValida(String nova) {
        if (nova == null || nova.isBlank()) {
            return null;
        }
        String limpa = nova.strip();
        if (limpa.length() > TAMANHO_DA_DESCRICAO) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("descricao", "TAMANHO",
                    "A descrição tem no máximo " + TAMANHO_DA_DESCRICAO + " caracteres.")));
        }
        return limpa;
    }
}
