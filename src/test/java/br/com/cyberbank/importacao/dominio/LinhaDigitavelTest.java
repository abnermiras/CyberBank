package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LinhaDigitavelTest {

    static final String FICTICIA = "23791.23454 67890.123457 67890.123457 5 13000000058000";

    @Test
    void o_valor_sao_os_dez_ultimos_digitos_em_centavos() {
        assertThat(LinhaDigitavel.de(FICTICIA).valorCentavos()).isEqualTo(58000L);
    }

    @Test
    void a_identidade_e_a_linha_so_com_digitos() {
        assertThat(LinhaDigitavel.de(FICTICIA).digitos())
                .hasSize(47)
                .containsOnlyDigits()
                .isEqualTo(FICTICIA.replaceAll("\\D", ""));
    }

    @Test
    void o_fator_conta_do_recomeco_em_1000_quando_a_referencia_e_recente() {
        assertThat(LinhaDigitavel.de(FICTICIA).vencimento(LocalDate.of(2025, 12, 1)))
                .isEqualTo(LocalDate.of(2025, 12, 19));
    }

    @Test
    void o_mesmo_fator_cai_no_primeiro_ciclo_quando_a_referencia_e_antiga() {
        assertThat(LinhaDigitavel.de(FICTICIA).vencimento(LocalDate.of(2001, 4, 1)))
                .isEqualTo(LocalDate.of(2001, 4, 29));
    }

    @Test
    void fator_abaixo_de_1000_so_existe_no_primeiro_ciclo() {
        String fator999 = "23791.23454 67890.123457 67890.123457 4 09990000058000";

        assertThat(LinhaDigitavel.de(fator999).vencimento(LocalDate.of(2026, 12, 4)))
                .isEqualTo(LocalDate.of(2000, 7, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "23791.23455 67890.123457 67890.123457 5 13000000058000",
            "23791.23454 67890.123458 67890.123457 5 13000000058000",
            "23791.23454 67890.123457 67890.123458 5 13000000058000",
            "23791.23454 67890.123457 67890.123457 6 13000000058000",
            "23791.23454 67890.123457 67890.123457 5 13000000058001",
            "23791.23454 67890.123457 67890.123457 5 1300000005800",
            ""
    })
    void digito_verificador_errado_ou_tamanho_errado_nao_e_boleto(String linha) {
        assertThatThrownBy(() -> LinhaDigitavel.de(linha))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }

    @Test
    void boleto_sem_vencimento_e_recusado() {
        String fatorZero = "23791.23454 67890.123457 67890.123457 1 00000000058000";

        assertThatThrownBy(() -> LinhaDigitavel.de(fatorZero))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }
}
