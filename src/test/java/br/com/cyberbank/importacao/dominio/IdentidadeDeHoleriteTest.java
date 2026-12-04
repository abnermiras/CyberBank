package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

class IdentidadeDeHoleriteTest {

    private static final String DIGITOS = "20270331" + "202703" + "000000500000" + "000000275000";

    @Test
    void ida_e_volta_pelos_digitos_preserva_datas_e_totais() {
        IdentidadeDeHolerite identidade = IdentidadeDeHolerite.de(DIGITOS);

        assertThat(identidade.dataPagamento()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(identidade.referencia()).isEqualTo(YearMonth.of(2027, 3));
        assertThat(identidade.totalVencimentos()).isEqualTo(500000L);
        assertThat(identidade.totalDescontos()).isEqualTo(275000L);
        assertThat(identidade.digitos()).isEqualTo(DIGITOS);
    }

    @Test
    void tem_trinta_e_oito_digitos_e_nada_alem_de_digitos() {
        assertThat(IdentidadeDeHolerite.de(DIGITOS).digitos()).hasSize(38).containsOnlyDigits();
    }

    @Test
    void formato_errado_nao_e_identidade() {
        assertThat(IdentidadeDeHolerite.valida(null)).isFalse();
        assertThat(IdentidadeDeHolerite.valida("")).isFalse();
        assertThat(IdentidadeDeHolerite.valida(DIGITOS + "0")).isFalse();
        assertThat(IdentidadeDeHolerite.valida("2027033a" + DIGITOS.substring(8))).isFalse();
        assertThat(IdentidadeDeHolerite.valida("20270231" + DIGITOS.substring(8))).isFalse();
        assertThat(IdentidadeDeHolerite.valida("20270331" + "202713" + DIGITOS.substring(14)))
                .isFalse();
        assertThatThrownBy(() -> IdentidadeDeHolerite.de("123"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
