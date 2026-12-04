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
import br.com.cyberbank.importacao.dominio.LoteDeHolerite.ItemInformado;

import org.junit.jupiter.api.Test;

class LoteDeHoleriteTest {

    private static final String DOCUMENTO = "20270331" + "202703" + "000000500000" + "000000275000";

    @Test
    void lote_valido_carrega_sentido_e_itens_com_a_descricao_aparada() {
        LoteDeHolerite lote = LoteDeHolerite.de(DOCUMENTO, SentidoEscolhido.SAIDA, 2L, 9L, List.of(
                new ItemInformado(3, "  IR Retido  ", 30000L),
                new ItemInformado(4, "INSS", 45000L)));

        assertThat(lote.sentido()).isEqualTo(SentidoEscolhido.SAIDA);
        assertThat(lote.itens()).containsExactly(
                new LinhaDeHolerite(3, "IR Retido", 30000L),
                new LinhaDeHolerite(4, "INSS", 45000L));
    }

    @Test
    void a_data_do_evento_e_a_data_de_pagamento_da_identidade() {
        LoteDeHolerite lote = LoteDeHolerite.de(DOCUMENTO, SentidoEscolhido.ENTRADA, 2L, 9L,
                List.of(new ItemInformado(1, "Salário Base", 500000L)));

        assertThat(lote.dataEvento()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(lote.origemDe(1L, lote.itens().get(0), 50L))
                .isEqualTo(new OrigemDeImportacao(1L, TipoDeDocumento.HOLERITE, DOCUMENTO, 1, 50L));
    }

    @Test
    void todos_os_erros_de_campo_voltam_de_uma_vez() {
        assertThatThrownBy(() -> LoteDeHolerite.de("123", null, null, null, List.of()))
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of("documento", "sentido", "meioId", "categoriaId", "itens"));
    }

    @Test
    void item_sem_linha_repetido_sem_descricao_ou_com_valor_nao_positivo_e_recusado() {
        assertThatThrownBy(() -> LoteDeHolerite.de(DOCUMENTO, SentidoEscolhido.SAIDA, 2L, 9L,
                Arrays.asList(
                        new ItemInformado(1, "IR", 100L),
                        new ItemInformado(1, "IR de novo", 100L),
                        new ItemInformado(null, "Sem linha", 100L),
                        new ItemInformado(2, " ", 100L),
                        new ItemInformado(3, "Negativo", -100L),
                        null)))
                .isInstanceOf(ValidacaoException.class)
                .extracting(e -> ((ValidacaoException) e).erros().stream()
                        .map(ErroDeValidacao::campo).toList())
                .isEqualTo(List.of("itens[1].linha", "itens[2].linha", "itens[3].descricao",
                        "itens[4].valor", "itens[5]"));
    }

    @Test
    void linha_ja_lancada_recusa_o_lote_inteiro() {
        LoteDeHolerite lote = LoteDeHolerite.de(DOCUMENTO, SentidoEscolhido.SAIDA, 2L, 9L, List.of(
                new ItemInformado(3, "IR Retido", 30000L),
                new ItemInformado(4, "INSS", 45000L)));

        assertThatThrownBy(() -> lote.exigirNenhumaLancada(Set.of(4)))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.LINHA_JA_LANCADA);
    }
}
