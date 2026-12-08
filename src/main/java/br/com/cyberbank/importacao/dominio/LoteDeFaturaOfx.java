package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record LoteDeFaturaOfx(Long contaId, Long meioId, YearMonth competencia, Long categoriaId,
                              Pagamento pagamento, List<Item> itens) {

    public record Pagamento(Long contaId, LocalDate data, long valorCentavos) {
    }

    public record Item(String chave, LocalDate data, String descricao, long valorCentavos,
                       Integer parcela, Integer parcelas, String compra, Long casarCom) {

        public boolean casa() {
            return casarCom != null;
        }

        public boolean ehParcela() {
            return parcela != null;
        }
    }

    public static LoteDeFaturaOfx de(Long contaId, Long meioId, YearMonth competencia,
            Long categoriaId, Pagamento pagamento, List<Item> itens) {

        List<ErroDeValidacao> erros = new ArrayList<>();
        if (contaId == null) {
            erros.add(new ErroDeValidacao("contaId", "OBRIGATORIO", "Escolha o cartão."));
        }
        if (meioId == null) {
            erros.add(new ErroDeValidacao("meioId", "OBRIGATORIO", "Escolha o cartão."));
        }
        if (competencia == null) {
            erros.add(new ErroDeValidacao("competencia", "OBRIGATORIO", "Escolha a fatura."));
        }
        if (pagamento != null && (pagamento.contaId() == null || pagamento.data() == null
                || pagamento.valorCentavos() <= 0)) {
            erros.add(new ErroDeValidacao("pagamento", "INCOMPLETO",
                    "O pagamento leva conta, dia e valor positivo."));
        }
        if (itens == null || itens.isEmpty()) {
            erros.add(new ErroDeValidacao("itens", "OBRIGATORIO", "Marque ao menos uma linha."));
        } else {
            validarItens(itens, categoriaId, erros);
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return new LoteDeFaturaOfx(contaId, meioId, competencia, categoriaId, pagamento,
                List.copyOf(itens));
    }

    private static void validarItens(List<Item> itens, Long categoriaId,
            List<ErroDeValidacao> erros) {
        Set<String> chaves = new HashSet<>();
        boolean algumNasce = false;
        for (int i = 0; i < itens.size(); i++) {
            Item item = itens.get(i);
            String campo = "itens[" + i + "].";
            if (item.chave() == null || !item.chave().matches("^[0-9a-f]{32}$")) {
                erros.add(new ErroDeValidacao(campo + "chave", "FORMATO", "Chave inválida."));
            } else if (!chaves.add(item.chave())) {
                erros.add(new ErroDeValidacao(campo + "chave", "REPETIDA", "Linha repetida."));
            }
            if (item.data() == null) {
                erros.add(new ErroDeValidacao(campo + "data", "OBRIGATORIO", "Informe a data."));
            }
            if (item.descricao() == null || item.descricao().isBlank()) {
                erros.add(new ErroDeValidacao(campo + "descricao", "OBRIGATORIO",
                        "Informe a descrição."));
            }
            if (item.valorCentavos() == 0) {
                erros.add(new ErroDeValidacao(campo + "valor", "ZERO", "Valor zero não se lança."));
            }
            if (item.ehParcela() && (item.parcelas() == null || item.parcela() < 1
                    || item.parcela() > item.parcelas() || item.parcelas() < 2
                    || item.valorCentavos() >= 0 || item.compra() == null
                    || !item.compra().matches("^[0-9a-f]{32}$"))) {
                erros.add(new ErroDeValidacao(campo + "parcela", "INCOERENTE",
                        "A parcela está fora do formato."));
            }
            algumNasce |= !item.casa();
        }
        if (algumNasce && categoriaId == null) {
            erros.add(new ErroDeValidacao("categoriaId", "OBRIGATORIO", "Escolha a categoria."));
        }
    }
}
