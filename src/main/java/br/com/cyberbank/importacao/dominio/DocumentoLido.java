package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

public record DocumentoLido(
        TipoDeDocumento tipo,
        LinhaDigitavel linhaDigitavel,
        String nossoNumero,
        String competencia,
        LocalDate vencimento,
        List<ItemImportado> itens) {

    public static DocumentoLido conferido(TipoDeDocumento tipo, LinhaDigitavel linhaDigitavel,
            String nossoNumero, String competencia, LocalDate vencimento,
            List<ItemImportado> itens, List<Long> totaisImpressos) {

        long valorDoDocumento = linhaDigitavel.valorCentavos();
        long somaDasLinhas = itens.stream().mapToLong(ItemImportado::valorCentavos).sum();

        if (itens.isEmpty()
                || totaisImpressos.isEmpty()
                || totaisImpressos.stream().anyMatch(total -> total != valorDoDocumento)
                || somaDasLinhas != valorDoDocumento) {
            throw new RegraDeDominioException(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
        }

        return new DocumentoLido(tipo, linhaDigitavel, nossoNumero, competencia, vencimento,
                List.copyOf(itens));
    }

    public String identidade() {
        return linhaDigitavel.digitos();
    }

    public long valorCentavos() {
        return linhaDigitavel.valorCentavos();
    }

    public List<ItemImportado> itensForaDe(Set<Integer> linhasLancadas) {
        return itens.stream().filter(item -> !linhasLancadas.contains(item.linha())).toList();
    }

    public long valorLancado(Set<Integer> linhasLancadas) {
        return itens.stream()
                .filter(item -> linhasLancadas.contains(item.linha()))
                .mapToLong(ItemImportado::valorCentavos)
                .sum();
    }
}
