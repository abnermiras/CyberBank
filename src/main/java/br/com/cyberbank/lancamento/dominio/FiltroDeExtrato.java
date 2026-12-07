package br.com.cyberbank.lancamento.dominio;

import java.time.LocalDate;
import java.util.Set;

public record FiltroDeExtrato(Long contaId, boolean somentePendentes, Set<Long> categorias,
                              Periodo periodo) {

    public record Periodo(LocalDate de, LocalDate ate, Set<Long> faturas) {
    }

    public FiltroDeExtrato(Long contaId, boolean somentePendentes) {
        this(contaId, somentePendentes, null, null);
    }

    public static FiltroDeExtrato tudo() {
        return new FiltroDeExtrato(null, false);
    }
}
