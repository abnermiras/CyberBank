package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.importacao.dominio.LoteParaLancar.LinhaInformada;

import org.junit.jupiter.api.Test;

class LoteParaLancarTest {

    private static final String DOCUMENTO = LinhaDigitavelTest.FICTICIA.replaceAll("\\D", "");
    private static final TipoDeDocumento NEON = TipoDeDocumento.BOLETO_CONDOMINIO_NEON;

    @Test
    void lote_valido_carrega_cada_linha_com_o_seu_documento_e_a_sua_categoria() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, 2L, List.of(
                linha(1, "  Gás do mês  ", 8000L, 9L),
                linha(4, "Desconto", -1000L, 10L)));

        LinhaDigitavel documento = LinhaDigitavel.de(DOCUMENTO);
        assertThat(lote.linhas()).containsExactly(
                new LoteParaLancar.Linha(documento, new ItemImportado(1, "Gás do mês", 8000L), 9L),
                new LoteParaLancar.Linha(documento, new ItemImportado(4, "Desconto", -1000L), 10L));
        assertThat(lote.documentos()).containsExactly(DOCUMENTO);
    }

    @Test
    void a_data_do_evento_e_o_vencimento_do_documento_da_linha() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, 2L, List.of(linha(1, "Gás", 8000L, 9L)));

        assertThat(lote.dataEvento(lote.linhas().get(0), LocalDate.of(2026, 12, 4)))
                .isEqualTo(LocalDate.of(2025, 12, 19));
    }

    @Test
    void a_origem_leva_a_fonte_o_documento_e_a_linha() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, 2L, List.of(linha(3, "Água", 7200L, 9L)));

        assertThat(lote.origemDe(7L, lote.linhas().get(0), 101L))
                .isEqualTo(new OrigemDeImportacao(7L, NEON, DOCUMENTO, 3, 101L));
    }

    @Test
    void todos_os_erros_de_campo_voltam_de_uma_vez() {
        assertCampos(() -> LoteParaLancar.de(null, null, List.of()), "tipo", "meioId", "itens");
    }

    @Test
    void item_invalido_e_recusado_pelo_campo() {
        assertCampos(() -> LoteParaLancar.de(NEON, 2L, Arrays.asList(
                        linha(1, "Gás", 8000L, 9L),
                        linha(1, "Gás de novo", 8000L, 9L),
                        linha(0, "Sem linha", 100L, 9L),
                        linha(2, " ", 100L, 9L),
                        linha(3, "Zerado", 0L, 9L),
                        linha(4, "Sem categoria", 100L, null),
                        new LinhaInformada("123", 5, "Sem documento", 100L, 9L),
                        null)),
                "itens[1].linha", "itens[2].linha", "itens[3].descricao", "itens[4].valor",
                "itens[5].categoriaId", "itens[6].documento", "itens[7]");
    }

    @Test
    void linha_que_ja_tem_origem_no_mesmo_documento_recusa_o_lote_inteiro() {
        LoteParaLancar lote = LoteParaLancar.de(NEON, 2L, List.of(
                linha(1, "Gás", 8000L, 9L), linha(2, "Condomínio", 40000L, 9L)));

        lote.exigirNenhumaLancada(Map.of(DOCUMENTO, Set.of(3, 4), "outro", Set.of(2)));
        assertThatThrownBy(() -> lote.exigirNenhumaLancada(Map.of(DOCUMENTO, Set.of(2))))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.LINHA_JA_LANCADA);
    }

    private static LinhaInformada linha(int posicao, String descricao, Long valor,
            Long categoriaId) {
        return new LinhaInformada(DOCUMENTO, posicao, descricao, valor, categoriaId);
    }

    private static void assertCampos(Runnable acao, String... campos) {
        assertThatThrownBy(acao::run)
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of(campos));
    }
}
