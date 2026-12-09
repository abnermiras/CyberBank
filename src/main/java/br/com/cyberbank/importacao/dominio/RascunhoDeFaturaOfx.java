package br.com.cyberbank.importacao.dominio;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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
        List<ErroDeValidacao> erros = new ArrayList<>();
        if (contaId == null) {
            erros.add(new ErroDeValidacao("contaId", "OBRIGATORIO", "Escolha o cartão."));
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
