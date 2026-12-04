package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.importacao.dominio.LoteParaLancar.ItemInformado;

import org.junit.jupiter.api.Test;

class LoteParaLancarTest {

    private static final String DOCUMENTO = LinhaDigitavelTest.FICTICIA.replaceAll("\\D", "");
    private static final TipoDeDocumento NEON = TipoDeDocumento.BOLETO_CONDOMINIO_NEON;

    @Test
    void lote_valido_carrega_os_itens_com_a_descricao_aparada() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, DOCUMENTO, 2L, 9L, List.of(
                new ItemInformado(1, "  Gás do mês  ", 8000L),
                new ItemInformado(4, "Desconto", -1000L)));

        assertThat(lote.itens()).containsExactly(
                new ItemImportado(1, "Gás do mês", 8000L),
                new ItemImportado(4, "Desconto", -1000L));
    }

    @Test
    void a_data_do_evento_e_o_vencimento_da_linha_digitavel() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, DOCUMENTO, 2L, 9L,
                List.of(new ItemInformado(1, "Gás", 8000L)));

        assertThat(lote.dataEvento(LocalDate.of(2026, 12, 4))).isEqualTo(LocalDate.of(2025, 12, 19));
    }

    @Test
    void a_origem_leva_a_fonte_o_documento_e_a_linha() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, DOCUMENTO, 2L, 9L,
                List.of(new ItemInformado(3, "Água", 7200L)));

        assertThat(lote.origemDe(7L, lote.itens().get(0), 101L))
                .isEqualTo(new OrigemDeImportacao(7L, NEON, DOCUMENTO, 3, 101L));
    }

    @Test
    void todos_os_erros_de_campo_voltam_de_uma_vez() {
        assertThatThrownBy(() -> LoteParaLancar.de(null, "123", null, null, List.of()))
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of("tipo", "documento", "meioId", "categoriaId", "itens"));
    }

    @Test
    void categoria_e_obrigatoria_nesta_tela() {
        assertCampos(() -> LoteParaLancar.de(NEON, DOCUMENTO, 2L, null,
                List.of(new ItemInformado(1, "Gás", 8000L))), "categoriaId");
    }

    @Test
    void item_sem_linha_repetido_sem_descricao_ou_sem_valor_e_recusado_pelo_campo() {
        assertCampos(() -> LoteParaLancar.de(NEON, DOCUMENTO, 2L, 9L, Arrays.asList(
                        new ItemInformado(1, "Gás", 8000L),
                        new ItemInformado(1, "Gás de novo", 8000L),
                        new ItemInformado(0, "Sem linha", 100L),
                        new ItemInformado(2, " ", 100L),
                        new ItemInformado(3, "Zerado", 0L),
                        null)),
                "itens[1].linha", "itens[2].linha", "itens[3].descricao", "itens[4].valor",
                "itens[5]");
    }

    @Test
    void linha_que_ja_tem_origem_recusa_o_lote_inteiro() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, DOCUMENTO, 2L, 9L, List.of(
                new ItemInformado(1, "Gás", 8000L), new ItemInformado(2, "Condomínio", 40000L)));

        lote.exigirNenhumaLancada(Set.of(3, 4));
        assertThatThrownBy(() -> lote.exigirNenhumaLancada(Set.of(2)))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.LINHA_JA_LANCADA);
    }

    private static void assertCampos(Runnable acao, String... campos) {
        assertThatThrownBy(acao::run)
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of(campos));
    }
}
