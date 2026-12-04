package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

public record HoleriteLido(
        IdentidadeDeHolerite identidade,
        long liquido,
        List<LinhaDeHolerite> itens) {

    public static HoleriteLido conferido(LocalDate dataPagamento, YearMonth referencia,
            long totalVencimentos, long totalDescontos, long liquido,
            List<LinhaDeHolerite> itens) {

        long somaDasLinhas = itens.stream().mapToLong(LinhaDeHolerite::valorCentavos).sum();

        if (itens.isEmpty()
                || itens.stream().anyMatch(item -> item.valorCentavos() <= 0)
                || somaDasLinhas != totalVencimentos + totalDescontos
                || totalVencimentos - totalDescontos != liquido) {
            throw new RegraDeDominioException(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
        }

        return new HoleriteLido(
                new IdentidadeDeHolerite(dataPagamento, referencia, totalVencimentos,
                        totalDescontos),
                liquido, List.copyOf(itens));
    }

    public LocalDate dataPagamento() {
        return identidade.dataPagamento();
    }

    public YearMonth referencia() {
        return identidade.referencia();
    }

    public long totalVencimentos() {
        return identidade.totalVencimentos();
    }

    public long totalDescontos() {
        return identidade.totalDescontos();
    }

    public List<LinhaDeHolerite> itensForaDe(Set<Integer> linhasLancadas) {
        return itens.stream().filter(item -> !linhasLancadas.contains(item.linha())).toList();
    }

    public long valorLancado(Set<Integer> linhasLancadas) {
        return itens.stream()
                .filter(item -> linhasLancadas.contains(item.linha()))
                .mapToLong(LinhaDeHolerite::valorCentavos)
                .sum();
    }
}
