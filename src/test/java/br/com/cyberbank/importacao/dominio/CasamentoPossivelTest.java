package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class CasamentoPossivelTest {

    private static final LocalDate DIA = LocalDate.of(2027, 1, 10);

    private static LinhaDeExtrato linha(String chave, int dias, long valor,
            TipoDeLinhaDeExtrato tipo) {
        return new LinhaDeExtrato(chave, DIA.plusDays(dias), chave, valor, tipo, null);
    }

    private static CasamentoPossivel possivel(TipoDeCasamento tipo, long id, int dias, long valor) {
        return new CasamentoPossivel(tipo, List.of(id), DIA.plusDays(dias), valor, valor, "x");
    }

    @Test
    void duas_linhas_iguais_nao_disputam_e_a_mais_proxima_fica_com_o_lancamento() {
        var escolhidos = CasamentoPossivel.distribuir(
                List.of(linha("a", 0, -100, TipoDeLinhaDeExtrato.COMUM),
                        linha("b", 2, -100, TipoDeLinhaDeExtrato.COMUM)),
                List.of(possivel(TipoDeCasamento.LANCAMENTO, 1, 2, -100)));

        assertThat(escolhidos).containsOnlyKeys("b");
    }

    @Test
    void pagamento_de_fatura_aceita_valor_diferente_mas_prefere_o_igual() {
        var pagamento = linha("f", 0, -1000, TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA);

        assertThat(CasamentoPossivel.distribuir(List.of(pagamento), List.of(
                possivel(TipoDeCasamento.PAGAMENTO_DE_FATURA, 1, 0, -900),
                possivel(TipoDeCasamento.PAGAMENTO_DE_FATURA, 2, 4, -1000))).get("f").lancamentoIds())
                .containsExactly(2L);
        assertThat(possivel(TipoDeCasamento.PAGAMENTO_DE_FATURA, 1, 0, -900).serveA(pagamento)).isTrue();
        assertThat(possivel(TipoDeCasamento.PAGAMENTO_DE_FATURA, 1, 0, -900)
                .serveA(linha("c", 0, -1000, TipoDeLinhaDeExtrato.COMUM))).isFalse();
    }

    @Test
    void cada_tipo_tem_a_sua_tolerancia_de_dias() {
        var linha = linha("a", 0, -100, TipoDeLinhaDeExtrato.COMUM);

        assertThat(possivel(TipoDeCasamento.BOLETO, 1, 10, -100).serveA(linha)).isTrue();
        assertThat(possivel(TipoDeCasamento.BOLETO, 1, 11, -100).serveA(linha)).isFalse();
        assertThat(possivel(TipoDeCasamento.LANCAMENTO, 1, 4, -100).serveA(linha)).isFalse();
        assertThat(possivel(TipoDeCasamento.HOLERITE, 1, 3, -100).serveA(linha)).isTrue();
    }
}
