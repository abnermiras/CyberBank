package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;

class HoleriteLidoTest {

    private static final LocalDate PAGAMENTO = LocalDate.of(2027, 3, 31);
    private static final YearMonth REFERENCIA = YearMonth.of(2027, 3);
    private static final List<LinhaDeHolerite> ITENS = List.of(
            new LinhaDeHolerite(1, "0010", "Salário Base", 500000),
            new LinhaDeHolerite(2, "5500", "IR Retido", 30000),
            new LinhaDeHolerite(3, "5560", "INSS", 45000));

    @Test
    void confere_quando_a_soma_e_os_totais_fecham() {
        HoleriteLido lido = HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 500000, 75000, 425000,
                ITENS);

        assertThat(lido.itens()).hasSize(3);
        assertThat(lido.identidade().dataPagamento()).isEqualTo(PAGAMENTO);
    }

    @Test
    void soma_diferente_de_vencimentos_mais_descontos_nao_confere() {
        assertNaoConfere(() -> HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 500000, 70000,
                430000, ITENS));
    }

    @Test
    void liquido_errado_nao_confere() {
        assertNaoConfere(() -> HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 500000, 75000,
                400000, ITENS));
    }

    @Test
    void sem_itens_ou_com_item_sem_valor_nao_confere() {
        assertNaoConfere(() -> HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 0, 0, 0, List.of()));
        assertNaoConfere(() -> HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 500000, 0, 500000,
                List.of(new LinhaDeHolerite(1, "0010", "Salário Base", 500000),
                        new LinhaDeHolerite(2, "9999", "Nada", 0))));
    }

    @Test
    void separa_o_que_ja_foi_lancado_do_que_falta() {
        HoleriteLido lido = HoleriteLido.conferido(PAGAMENTO, REFERENCIA, 500000, 75000, 425000,
                ITENS);

        assertThat(lido.itensForaDe(Set.of(2))).extracting(LinhaDeHolerite::linha)
                .containsExactly(1, 3);
        assertThat(lido.valorLancado(Set.of(1, 3))).isEqualTo(545000L);
    }

    private static void assertNaoConfere(Runnable leitura) {
        assertThatThrownBy(leitura::run)
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
    }
}
