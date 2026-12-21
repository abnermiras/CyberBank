package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.importacao.dominio.LoteDeHolerite.LinhaInformada;

import org.junit.jupiter.api.Test;

class LoteDeHoleriteTest {

    private static final String MENSAL = "20270331" + "202703" + "000000500000" + "000000275000";
    private static final String ADIANTAMENTO =
            "20270315" + "202703" + "000000200000" + "000000000000";

    private static LinhaInformada entrada(String documento, int linha, String descricao,
            long valor) {
        return new LinhaInformada(documento, linha, descricao, valor, SentidoEscolhido.ENTRADA,
                9L, 2L);
    }

    private static LinhaInformada saida(String documento, int linha, String descricao,
            long valor) {
        return new LinhaInformada(documento, linha, descricao, valor, SentidoEscolhido.SAIDA,
                8L, 3L);
    }

    @Test
    void linhas_de_varios_holerites_carregam_o_seu_sentido_categoria_meio_e_data() {
        LoteDeHolerite lote = LoteDeHolerite.de(List.of(
                entrada(ADIANTAMENTO, 1, "  Adiant Quinzenal  ", 200000L),
                entrada(MENSAL, 1, "Salário Base", 500000L),
                saida(MENSAL, 2, "Adiant Quinzenal", 200000L)));

        assertThat(lote.linhas()).extracting(LoteDeHolerite.Linha::descricao,
                LoteDeHolerite.Linha::sentido, LoteDeHolerite.Linha::meioId,
                LoteDeHolerite.Linha::dataEvento)
                .containsExactly(
                        tuple("Adiant Quinzenal",
                                SentidoEscolhido.ENTRADA, 2L, LocalDate.of(2027, 3, 15)),
                        tuple("Salário Base",
                                SentidoEscolhido.ENTRADA, 2L, LocalDate.of(2027, 3, 31)),
                        tuple("Adiant Quinzenal",
                                SentidoEscolhido.SAIDA, 3L, LocalDate.of(2027, 3, 31)));
        assertThat(lote.documentos()).containsExactlyInAnyOrder(MENSAL, ADIANTAMENTO);
        assertThat(lote.meios()).containsExactlyInAnyOrder(2L, 3L);
        assertThat(lote.origemDe(1L, lote.linhas().get(1), 50L))
                .isEqualTo(new OrigemDeImportacao(1L, TipoDeDocumento.HOLERITE, MENSAL, 1, 50L));
    }

    @Test
    void o_holerite_inteiro_com_os_sentidos_certos_fecha_com_os_totais() {
        LoteDeHolerite lote = LoteDeHolerite.de(List.of(
                entrada(MENSAL, 1, "Salário Base", 500000L),
                saida(MENSAL, 2, "Adiant Quinzenal", 200000L),
                saida(MENSAL, 3, "IR Retido", 30000L),
                saida(MENSAL, 4, "INSS", 45000L)));

        assertThat(lote.linhas()).hasSize(4);
    }

    @Test
    void entradas_acima_dos_vencimentos_de_um_holerite_sao_recusadas() {
        assertThatThrownBy(() -> LoteDeHolerite.de(List.of(
                entrada(MENSAL, 1, "Salário Base", 500000L),
                entrada(MENSAL, 2, "Adiant Quinzenal", 200000L))))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.SENTIDO_NAO_CONFERE);
    }

    @Test
    void saida_num_holerite_sem_descontos_e_recusada() {
        assertThatThrownBy(() -> LoteDeHolerite.de(List.of(
                saida(ADIANTAMENTO, 1, "Adiant Quinzenal", 200000L))))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.SENTIDO_NAO_CONFERE);
    }

    @Test
    void sem_itens_e_validacao() {
        assertThatThrownBy(() -> LoteDeHolerite.de(List.of()))
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of("itens"));
    }

    @Test
    void todos_os_erros_de_cada_item_voltam_de_uma_vez() {
        assertThatThrownBy(() -> LoteDeHolerite.de(Arrays.asList(
                entrada(MENSAL, 1, "Salário", 100L),
                entrada(MENSAL, 1, "Salário de novo", 100L),
                new LinhaInformada("123", null, " ", -1L, null, null, null),
                null)))
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of("itens[1].linha", "itens[2].documento", "itens[2].linha",
                        "itens[2].descricao", "itens[2].valor", "itens[2].sentido",
                        "itens[2].categoriaId", "itens[2].meioId", "itens[3]"));
    }

    @Test
    void a_mesma_linha_em_holerites_diferentes_nao_e_repetida() {
        LoteDeHolerite lote = LoteDeHolerite.de(List.of(
                entrada(ADIANTAMENTO, 1, "Adiant Quinzenal", 200000L),
                entrada(MENSAL, 1, "Salário Base", 500000L)));

        assertThat(lote.linhas()).hasSize(2);
    }

    @Test
    void linha_ja_lancada_de_qualquer_holerite_recusa_o_lote_inteiro() {
        LoteDeHolerite lote = LoteDeHolerite.de(List.of(
                entrada(ADIANTAMENTO, 1, "Adiant Quinzenal", 200000L),
                saida(MENSAL, 4, "INSS", 45000L)));

        assertThatThrownBy(() -> lote.exigirNenhumaLancada(Map.of(MENSAL, Set.of(4))))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.LINHA_JA_LANCADA);
    }
}
