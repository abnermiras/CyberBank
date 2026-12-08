package br.com.cyberbank.importacao.aplicacao;

import java.time.LocalDate;
import java.time.YearMonth;

public record FaturaParaImportar(YearMonth competencia, Long faturaId, String status,
                                 LocalDate dataFechamento, LocalDate dataVencimento) {

    public static final String CRIAR = "CRIAR";

    public boolean aCriar() {
        return faturaId == null;
    }

    public boolean contem(LocalDate dia, LocalDate fechamentoAnterior) {
        return dia.isAfter(fechamentoAnterior) && !dia.isAfter(dataFechamento);
    }
}
