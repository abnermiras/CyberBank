package br.com.cyberbank.lancamento.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.lancamento.dominio.ComparacaoComAMedia.Linha;
import br.com.cyberbank.lancamento.dominio.ComparacaoComAMedia.Resultado;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.GastoDeCategoria;

import org.junit.jupiter.api.Test;

class ComparacaoComAMediaTest {

    private static final YearMonth FOCO = YearMonth.of(2026, 12);

    private static GastoDeCategoria mercado(long valor) {
        return new GastoDeCategoria(1L, "Mercado", "OLIVA", valor, 1);
    }

    private static GastoDeCategoria lazer(long valor) {
        return new GastoDeCategoria(3L, "Lazer", "MALVA", valor, 1);
    }

    @Test
    void com_menos_de_tres_meses_de_historico_nao_compara() {
        Map<YearMonth, List<GastoDeCategoria>> gasto = Map.of(
                FOCO, List.of(mercado(100000)),
                FOCO.minusMonths(1), List.of(mercado(50000)),
                FOCO.minusMonths(2), List.of(mercado(50000)));

        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, FOCO.minusMonths(2), gasto);

        assertThat(resultado.compara()).isFalse();
        assertThat(resultado.mesesNaMedia()).isEqualTo(2);
        assertThat(resultado.linhas()).isEmpty();
    }

    @Test
    void ambiente_sem_lancamento_nenhum_nao_compara() {
        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, null, Map.of());

        assertThat(resultado.compara()).isFalse();
        assertThat(resultado.mesesNaMedia()).isZero();
    }

    @Test
    void a_media_conta_so_desde_o_primeiro_mes_e_mes_sem_gasto_vale_zero() {
        Map<YearMonth, List<GastoDeCategoria>> gasto = new HashMap<>();
        gasto.put(FOCO, List.of(mercado(90000)));
        gasto.put(FOCO.minusMonths(4), List.of(mercado(120000)));

        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, FOCO.minusMonths(4), gasto);

        assertThat(resultado.compara()).isTrue();
        assertThat(resultado.mesesNaMedia()).isEqualTo(4);
        assertThat(resultado.linhas()).singleElement().satisfies(linha -> {
            assertThat(linha.mediaCentavos()).isEqualTo(30000);
            assertThat(linha.diferencaCentavos()).isEqualTo(60000);
            assertThat(linha.diferencaPercentual()).isEqualTo(200);
        });
    }

    @Test
    void a_janela_tem_no_maximo_doze_meses_e_nao_inclui_o_foco() {
        Map<YearMonth, List<GastoDeCategoria>> gasto = new HashMap<>();
        gasto.put(FOCO, List.of(mercado(12000)));
        gasto.put(FOCO.minusMonths(13), List.of(mercado(999999)));
        for (int i = 1; i <= 12; i++) {
            gasto.put(FOCO.minusMonths(i), List.of(mercado(12000)));
        }

        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, FOCO.minusMonths(30), gasto);

        assertThat(resultado.mesesNaMedia()).isEqualTo(12);
        assertThat(resultado.linhas().getFirst().mediaCentavos()).isEqualTo(12000);
        assertThat(resultado.linhas().getFirst().diferencaCentavos()).isZero();
    }

    @Test
    void a_ordem_e_pela_maior_diferenca_em_reais_e_nao_em_percentual() {
        Map<YearMonth, List<GastoDeCategoria>> gasto = new HashMap<>();
        gasto.put(FOCO, List.of(mercado(240000), lazer(4000)));
        for (int i = 1; i <= 3; i++) {
            gasto.put(FOCO.minusMonths(i), List.of(mercado(200000), lazer(1000)));
        }

        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, FOCO.minusMonths(3), gasto);

        assertThat(resultado.linhas()).extracting(Linha::nome).containsExactly("Mercado", "Lazer");
        assertThat(resultado.linhas().get(1).diferencaPercentual()).isEqualTo(300);
    }

    @Test
    void categoria_que_sumiu_no_foco_aparece_com_a_queda_e_a_nova_vem_sem_percentual() {
        Map<YearMonth, List<GastoDeCategoria>> gasto = new HashMap<>();
        gasto.put(FOCO, List.of(lazer(5000)));
        for (int i = 1; i <= 3; i++) {
            gasto.put(FOCO.minusMonths(i), List.of(mercado(30000)));
        }

        Resultado resultado = ComparacaoComAMedia.calcular(FOCO, FOCO.minusMonths(3), gasto);

        assertThat(resultado.linhas()).satisfiesExactly(
                mercado -> {
                    assertThat(mercado.noMesCentavos()).isZero();
                    assertThat(mercado.diferencaCentavos()).isEqualTo(-30000);
                    assertThat(mercado.diferencaPercentual()).isEqualTo(-100);
                },
                lazer -> assertThat(lazer.diferencaPercentual()).isNull());
    }
}
