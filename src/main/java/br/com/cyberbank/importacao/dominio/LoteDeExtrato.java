package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record LoteDeExtrato(Long contaId, LocalDate de, LocalDate ate, Long saldoInicialCentavos,
                            boolean redefinirAbertura, List<Item> itens, List<String> ignoradas) {

    public record Item(String chave, LocalDate data, String descricao, long valorCentavos,
                       TipoDeLinhaDeExtrato tipo, DecisaoDoExtrato decisao, Long categoriaId,
                       Long meioId, Long outraContaId, List<Long> lancamentoIds) {

        public LinhaDeExtrato comoLinha() {
            return new LinhaDeExtrato(chave, data, descricao, valorCentavos, tipo, null);
        }
    }

    public static LoteDeExtrato de(Long contaId, LocalDate de, LocalDate ate, Long saldoInicial,
            boolean redefinirAbertura, List<Item> itens, List<String> ignoradas) {

        List<ErroDeValidacao> erros = new ArrayList<>();
        exigir(contaId != null, "contaId", "Escolha a conta.", erros);
        exigir(de != null, "de", "Informe o período do arquivo.", erros);
        exigir(ate != null, "ate", "Informe o período do arquivo.", erros);
        exigir(!redefinirAbertura || saldoInicial != null, "saldoInicial",
                "A abertura precisa do saldo inicial.", erros);

        List<Item> lancaveis = itens == null ? List.of() : itens;
        List<String> descartadas = ignoradas == null ? List.of() : ignoradas;
        exigir(redefinirAbertura || !lancaveis.isEmpty() || !descartadas.isEmpty(), "itens",
                "Não há linha para efetivar.", erros);

        Set<String> chaves = new HashSet<>();
        Set<Long> casados = new HashSet<>();
        for (int i = 0; i < lancaveis.size(); i++) {
            validar(lancaveis.get(i), "itens[" + i + "].", chaves, casados, erros);
        }
        for (int i = 0; i < descartadas.size(); i++) {
            validarChave(descartadas.get(i), "ignoradas[" + i + "]", chaves, erros);
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return new LoteDeExtrato(contaId, de, ate, saldoInicial, redefinirAbertura,
                List.copyOf(lancaveis), List.copyOf(descartadas));
    }

    private static void validar(Item item, String campo, Set<String> chaves, Set<Long> casados,
            List<ErroDeValidacao> erros) {

        validarChave(item.chave(), campo + "chave", chaves, erros);
        exigir(item.data() != null, campo + "data", "Informe a data.", erros);
        exigir(item.tipo() != null, campo + "tipo", "Informe o tipo da linha.", erros);
        exigir(item.valorCentavos() != 0, campo + "valor", "Valor zero não se lança.", erros);

        boolean rendimento = item.tipo() == TipoDeLinhaDeExtrato.RENDIMENTO;
        switch (item.decisao()) {
            case LANCAR -> {
                if (item.tipo() == TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA) {
                    erros.add(new ErroDeValidacao(campo + "decisao", "NAO_SE_APLICA",
                            "Pagamento de fatura não é gasto: ele casa com a fatura."));
                }
                exigir(rendimento || item.meioId() != null, campo + "meioId",
                        "Escolha o meio de pagamento.", erros);
                exigir(rendimento || temTexto(item.descricao()), campo + "descricao",
                        "Informe a descrição.", erros);
            }
            case TRANSFERIR -> {
                if (item.tipo() != TipoDeLinhaDeExtrato.COMUM) {
                    erros.add(new ErroDeValidacao(campo + "decisao", "NAO_SE_APLICA",
                            "Esta linha não é transferência entre contas."));
                }
                exigir(item.outraContaId() != null, campo + "outraContaId",
                        "Escolha a outra conta.", erros);
                exigir(temTexto(item.descricao()), campo + "descricao", "Informe a descrição.",
                        erros);
            }
            case CASAR -> {
                exigir(item.lancamentoIds() != null && !item.lancamentoIds().isEmpty(),
                        campo + "lancamentoIds", "Informe o lançamento que casa.", erros);
                if (item.lancamentoIds() != null) {
                    for (Long id : item.lancamentoIds()) {
                        if (id == null || !casados.add(id)) {
                            erros.add(new ErroDeValidacao(campo + "lancamentoIds", "REPETIDO",
                                    "Um lançamento casa com uma linha só."));
                        }
                    }
                }
            }
            case null, default -> erros.add(new ErroDeValidacao(campo + "decisao", "NAO_SE_APLICA",
                    "Só entra no lote a linha que se lança, casa ou transfere."));
        }
    }

    private static boolean temTexto(String texto) {
        return texto != null && !texto.isBlank();
    }

    private static void validarChave(String chave, String campo, Set<String> chaves,
            List<ErroDeValidacao> erros) {
        if (chave == null || !chave.matches("^[0-9a-f]{32}$")) {
            erros.add(new ErroDeValidacao(campo, "FORMATO", "Chave inválida."));
        } else if (!chaves.add(chave)) {
            erros.add(new ErroDeValidacao(campo, "REPETIDA", "Linha repetida."));
        }
    }

    private static void exigir(boolean condicao, String campo, String mensagem,
            List<ErroDeValidacao> erros) {
        if (!condicao) {
            erros.add(new ErroDeValidacao(campo, "OBRIGATORIO", mensagem));
        }
    }
}
