package br.com.cyberbank.importacao.dominio;

import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record RascunhoDeFaturaOfx(String chave, Long categoriaId, boolean ignorada,
                                  String descricao, boolean lancarComoNovo) {

    public static final int TAMANHO_DA_DESCRICAO = 200;

    public enum Acao {
        CLASSIFICAR,
        IGNORAR,
        LIMPAR,
        DESCREVER,
        LANCAR_COMO_NOVO,
        CASAR
    }

    public static RascunhoDeFaturaOfx vazio(String chave) {
        return new RascunhoDeFaturaOfx(chave, null, false, null, false);
    }

    public RascunhoDeFaturaOfx aplicando(Acao acao, Long novaCategoriaId, String novaDescricao) {
        return switch (acao) {
            case CLASSIFICAR -> {
                if (novaCategoriaId == null) {
                    throw new ValidacaoException(List.of(new ErroDeValidacao("categoriaId",
                            "OBRIGATORIO", "Escolha a categoria.")));
                }
                yield new RascunhoDeFaturaOfx(chave, novaCategoriaId, false, descricao,
                        lancarComoNovo);
            }
            case IGNORAR -> new RascunhoDeFaturaOfx(chave, null, true, descricao, lancarComoNovo);
            case LIMPAR -> new RascunhoDeFaturaOfx(chave, null, false, descricao, lancarComoNovo);
            case DESCREVER -> new RascunhoDeFaturaOfx(chave, categoriaId, ignorada,
                    descricaoValida(novaDescricao), lancarComoNovo);
            case LANCAR_COMO_NOVO -> new RascunhoDeFaturaOfx(chave, categoriaId, ignorada,
                    descricao, true);
            case CASAR -> new RascunhoDeFaturaOfx(chave, null, ignorada, descricao, false);
        };
    }

    public boolean semEscolha() {
        return categoriaId == null && !ignorada && descricao == null && !lancarComoNovo;
    }

    private static String descricaoValida(String novaDescricao) {
        if (novaDescricao == null || novaDescricao.isBlank()) {
            return null;
        }
        String limpa = novaDescricao.strip();
        if (limpa.length() > TAMANHO_DA_DESCRICAO) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("descricao", "TAMANHO",
                    "A descrição tem no máximo " + TAMANHO_DA_DESCRICAO + " caracteres.")));
        }
        return limpa;
    }

    public static Set<String> chavesDoPedido(Long contaId, List<String> chaves, Acao acao) {
        return ChavesDoPedido.validas(contaId, chaves, acao);
    }
}
