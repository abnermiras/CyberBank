package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.erro.ValidacaoException;

import org.junit.jupiter.api.Test;

class LoteDeExtratoTest {

    private static final LocalDate DE = LocalDate.of(2026, 11, 1);
    private static final LocalDate ATE = LocalDate.of(2026, 11, 30);

    @Test
    void aceita_lancar_casar_transferir_e_rendimento_sem_meio() {
        LoteDeExtrato lote = lote(false,
                item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.LANCAR, 1L, null, null),
                item("b", TipoDeLinhaDeExtrato.RENDIMENTO, DecisaoDoExtrato.LANCAR, null, null,
                        null),
                item("c", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.TRANSFERIR, null, 9L, null),
                item("d", TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA, DecisaoDoExtrato.CASAR, null,
                        null, List.of(5L)));

        assertThat(lote.itens()).hasSize(4);
    }

    @Test
    void pagamento_de_fatura_nao_se_lanca_nem_se_transfere() {
        recusa(item("a", TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA, DecisaoDoExtrato.LANCAR, 1L,
                null, null));
        recusa(item("a", TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA, DecisaoDoExtrato.TRANSFERIR,
                null, 9L, null));
    }

    @Test
    void recusa_o_que_falta_e_a_decisao_que_nao_entra_no_lote() {
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.LANCAR, null, null, null));
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.TRANSFERIR, null, null,
                null));
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.CASAR, null, null,
                List.of()));
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.ADIAR, null, null, null));
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, null, null, null, null));
    }

    @Test
    void recusa_chave_repetida_e_lancamento_em_duas_linhas() {
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.LANCAR, 1L, null, null),
                item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.LANCAR, 1L, null, null));
        recusa(item("a", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.CASAR, null, null,
                        List.of(5L)),
                item("b", TipoDeLinhaDeExtrato.COMUM, DecisaoDoExtrato.CASAR, null, null,
                        List.of(5L)));
    }

    @Test
    void lote_vazio_so_vale_para_redefinir_a_abertura() {
        assertThat(lote(true).itens()).isEmpty();
        recusa();
    }

    private static void recusa(LoteDeExtrato.Item... itens) {
        assertThatThrownBy(() -> lote(false, itens)).isInstanceOf(ValidacaoException.class);
    }

    private static LoteDeExtrato lote(boolean redefinir, LoteDeExtrato.Item... itens) {
        return LoteDeExtrato.de(4L, DE, ATE, 500000L, redefinir, List.of(itens), List.of());
    }

    private static LoteDeExtrato.Item item(String letra, TipoDeLinhaDeExtrato tipo,
            DecisaoDoExtrato decisao, Long meio, Long outraConta, List<Long> lancamentos) {
        return new LoteDeExtrato.Item(letra.repeat(32), DE, "Linha", -1500, tipo, decisao, null,
                meio, outraConta, lancamentos);
    }
}
