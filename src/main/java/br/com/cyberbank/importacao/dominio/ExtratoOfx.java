package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.List;

public record ExtratoOfx(LocalDate de, LocalDate ate, Long saldoCentavos, LocalDate saldoEm,
                         Long rendimentoCentavos, boolean deCartao,
                         List<TransacaoOfx> transacoes) {

    public ExtratoOfx {
        transacoes = List.copyOf(transacoes);
    }

    public ExtratoOfx(LocalDate de, LocalDate ate, Long saldoCentavos,
            List<TransacaoOfx> transacoes) {
        this(de, ate, saldoCentavos, null, null, false, transacoes);
    }
}
