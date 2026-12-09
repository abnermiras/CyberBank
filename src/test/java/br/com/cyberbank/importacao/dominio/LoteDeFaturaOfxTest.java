package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;

import org.junit.jupiter.api.Test;

class LoteDeFaturaOfxTest {

    private static final String UMA = "0123456789abcdef0123456789abcdef";
    private static final String OUTRA = "fedcba9876543210fedcba9876543210";
    private static final YearMonth MES = YearMonth.of(2026, 11);

    private static LoteDeFaturaOfx.Item item(String chave, Long casarCom, Long categoriaId) {
        return new LoteDeFaturaOfx.Item(chave, LocalDate.of(2026, 11, 3), "Banca", -1000, null,
                null, null, casarCom, categoriaId);
    }

    @Test
    void linha_sem_categoria_entra_e_fica_pendente() {
        LoteDeFaturaOfx lote = LoteDeFaturaOfx.de(1L, 2L, MES, null,
                List.of(item(UMA, null, null)), List.of(OUTRA));

        assertThat(lote.itens()).singleElement()
                .extracting(LoteDeFaturaOfx.Item::categoriaId).isNull();
        assertThat(lote.ignorados()).containsExactly(OUTRA);
        assertThat(lote.temLancavel()).isTrue();
    }

    @Test
    void lote_so_de_ignoradas_vale_e_nao_tem_lancavel() {
        LoteDeFaturaOfx lote = LoteDeFaturaOfx.de(1L, 2L, MES, null, null, List.of(UMA));

        assertThat(lote.temLancavel()).isFalse();
    }

    @Test
    void a_mesma_linha_nao_e_lancada_e_ignorada_ao_mesmo_tempo() {
        assertThatThrownBy(() -> LoteDeFaturaOfx.de(1L, 2L, MES, null,
                List.of(item(UMA, null, 5L)), List.of(UMA)))
                .isInstanceOf(ValidacaoException.class)
                .satisfies(erro -> assertThat(((ValidacaoException) erro).erros())
                        .extracting(ErroDeValidacao::codigo).contains("REPETIDA"));
    }

    @Test
    void linha_que_casa_nao_leva_categoria_e_lote_vazio_e_recusado() {
        assertThatThrownBy(() -> LoteDeFaturaOfx.de(1L, 2L, MES, null,
                List.of(item(UMA, 9L, 5L)), List.of()))
                .isInstanceOf(ValidacaoException.class)
                .satisfies(erro -> assertThat(((ValidacaoException) erro).erros())
                        .extracting(ErroDeValidacao::codigo).contains("NAO_SE_APLICA"));
        assertThatThrownBy(() -> LoteDeFaturaOfx.de(1L, 2L, MES, null, List.of(), List.of()))
                .isInstanceOf(ValidacaoException.class);
    }
}
