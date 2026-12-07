package br.com.cyberbank.lancamento.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.Bucket;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.CategoriaDoRelatorio;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo.BucketNoMes;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo.LinhaDeCategoria;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo.Mes;

import org.junit.jupiter.api.Test;

class RelatorioDoPeriodoTest {

    private static final YearMonth OUT = YearMonth.of(2026, 10);
    private static final YearMonth NOV = YearMonth.of(2026, 11);
    private static final YearMonth DEZ = YearMonth.of(2026, 12);
    private static final List<YearMonth> MESES = List.of(OUT, NOV, DEZ);

    private static final CategoriaDoRelatorio MORADIA =
            new CategoriaDoRelatorio(1L, 1L, "Moradia", "AZUL", Sentido.SAIDA, false);
    private static final CategoriaDoRelatorio ALUGUEL =
            new CategoriaDoRelatorio(2L, 1L, "Aluguel", "AZUL", Sentido.SAIDA, false);
    private static final CategoriaDoRelatorio LAZER =
            new CategoriaDoRelatorio(3L, 3L, "Lazer", "MALVA", Sentido.SAIDA, false);
    private static final CategoriaDoRelatorio SALARIO =
            new CategoriaDoRelatorio(4L, 4L, "Salário", "TEAL", Sentido.ENTRADA, false);
    private static final CategoriaDoRelatorio PAGAMENTO_DE_FATURA =
            new CategoriaDoRelatorio(9L, 9L, "Pagamento de fatura", null, Sentido.SAIDA, true);

    private static final Map<Long, CategoriaDoRelatorio> CATEGORIAS = Map.of(
            1L, MORADIA, 2L, ALUGUEL, 3L, LAZER, 4L, SALARIO, 9L, PAGAMENTO_DE_FATURA);

    private static BucketNoMes em(YearMonth mes, Long categoriaId, Sentido sentido, long valor) {
        return new BucketNoMes(mes, new Bucket(categoriaId, sentido, valor, 1));
    }

    @Test
    void a_serie_tem_todo_mes_do_periodo_mesmo_o_que_nao_teve_movimento() {
        List<Mes> serie = RelatorioDoPeriodo.serie(MESES, List.of(
                em(OUT, 4L, Sentido.ENTRADA, 500000),
                em(DEZ, 3L, Sentido.SAIDA, 20000)), CATEGORIAS);

        assertThat(serie).extracting(Mes::mes).containsExactly(OUT, NOV, DEZ);
        assertThat(serie.get(0).entrouCentavos()).isEqualTo(500000);
        assertThat(serie.get(1).entrouCentavos()).isZero();
        assertThat(serie.get(1).saiuCentavos()).isZero();
        assertThat(serie.get(2).saiuCentavos()).isEqualTo(20000);
    }

    @Test
    void a_linha_da_categoria_traz_o_valor_de_cada_mes_alinhado_a_serie() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(OUT, 3L, Sentido.SAIDA, 10000),
                em(DEZ, 3L, Sentido.SAIDA, 30000)), CATEGORIAS);

        assertThat(linhas).singleElement().satisfies(lazer -> {
            assertThat(lazer.porMes()).containsExactly(10000L, 0L, 30000L);
            assertThat(lazer.totalCentavos()).isEqualTo(40000);
        });
    }

    @Test
    void a_filha_soma_na_raiz_e_aparece_aberta_dentro_dela() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(NOV, 2L, Sentido.SAIDA, 180000),
                em(NOV, 1L, Sentido.SAIDA, 30000)), CATEGORIAS);

        assertThat(linhas).singleElement().satisfies(moradia -> {
            assertThat(moradia.totalCentavos()).isEqualTo(210000);
            assertThat(moradia.filhas()).extracting(LinhaDeCategoria::nome)
                    .as("o que caiu direto na raiz aparece ao lado das filhas, senão elas não somam a raiz")
                    .containsExactly("Aluguel", "Moradia");
        });
    }

    @Test
    void raiz_sem_filha_nao_repete_a_si_mesma_como_filha() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(NOV, 3L, Sentido.SAIDA, 5000)), CATEGORIAS);

        assertThat(linhas.getFirst().filhas()).isEmpty();
    }

    @Test
    void o_estorno_abate_o_mes_dele_e_a_categoria_pode_ficar_negativa() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(OUT, 3L, Sentido.SAIDA, 20000),
                em(NOV, 3L, Sentido.ENTRADA, 20000)), CATEGORIAS);

        assertThat(linhas).singleElement().satisfies(lazer -> {
            assertThat(lazer.porMes()).containsExactly(20000L, -20000L, 0L);
            assertThat(lazer.totalCentavos())
                    .as("zerou no período, mas teve movimento: continua na matriz")
                    .isZero();
        });
    }

    @Test
    void categoria_de_sistema_e_entrada_nao_sao_gasto() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(NOV, 9L, Sentido.SAIDA, 300000),
                em(NOV, 4L, Sentido.ENTRADA, 500000),
                em(NOV, 3L, Sentido.SAIDA, 1000)), CATEGORIAS);

        assertThat(linhas).extracting(LinhaDeCategoria::nome).containsExactly("Lazer");
    }

    @Test
    void mes_fora_do_periodo_nao_entra_nas_linhas() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(YearMonth.of(2026, 1), 3L, Sentido.SAIDA, 99999),
                em(DEZ, 3L, Sentido.SAIDA, 1000)), CATEGORIAS);

        assertThat(linhas.getFirst().totalCentavos()).isEqualTo(1000);
    }

    @Test
    void sem_categoria_aparece_e_as_linhas_descem_do_maior_para_o_menor() {
        List<LinhaDeCategoria> linhas = RelatorioDoPeriodo.categorias(MESES, List.of(
                em(DEZ, null, Sentido.SAIDA, 7000),
                em(DEZ, 2L, Sentido.SAIDA, 180000),
                em(DEZ, 3L, Sentido.SAIDA, 20000)), CATEGORIAS);

        assertThat(linhas).extracting(LinhaDeCategoria::nome)
                .containsExactly("Moradia", "Lazer", null);
    }
}
