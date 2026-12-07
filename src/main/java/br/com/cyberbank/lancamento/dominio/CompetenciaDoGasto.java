package br.com.cyberbank.lancamento.dominio;

import java.time.LocalDate;
import java.time.YearMonth;

public final class CompetenciaDoGasto {

    private CompetenciaDoGasto() {
    }

    public static YearMonth de(YearMonth competenciaDaFatura, YearMonth mesDoEfeito) {
        return competenciaDaFatura != null ? competenciaDaFatura : mesDoEfeito;
    }

    public static YearMonth de(YearMonth competenciaDaFatura, LocalDate dataEfeito) {
        return de(competenciaDaFatura, YearMonth.from(dataEfeito));
    }
}
