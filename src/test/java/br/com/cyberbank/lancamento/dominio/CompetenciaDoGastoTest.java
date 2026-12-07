package br.com.cyberbank.lancamento.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

class CompetenciaDoGastoTest {

    @Test
    void a_compra_no_credito_depois_do_fechamento_conta_no_mes_da_fatura() {
        YearMonth mes = CompetenciaDoGasto.de(YearMonth.of(2026, 12), LocalDate.of(2026, 11, 28));

        assertThat(mes).isEqualTo(YearMonth.of(2026, 12));
    }

    @Test
    void a_parcela_conta_no_mes_da_fatura_dela_e_nao_no_da_compra() {
        YearMonth mes = CompetenciaDoGasto.de(YearMonth.of(2027, 2), LocalDate.of(2026, 11, 28));

        assertThat(mes).isEqualTo(YearMonth.of(2027, 2));
    }

    @Test
    void sem_fatura_conta_o_mes_em_que_o_dinheiro_sai_da_conta() {
        LocalDate vencimentoDoBoleto = LocalDate.of(2026, 12, 10);

        assertThat(CompetenciaDoGasto.de(null, vencimentoDoBoleto))
                .isEqualTo(YearMonth.of(2026, 12));
    }
}
