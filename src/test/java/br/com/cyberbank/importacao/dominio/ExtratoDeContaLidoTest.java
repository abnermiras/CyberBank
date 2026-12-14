package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;

class ExtratoDeContaLidoTest {

    private static final LocalDate INICIO = LocalDate.of(2027, 1, 1);
    private static final LocalDate FIM = LocalDate.of(2027, 1, 31);

    private static TransacaoOfx saida(long valor, String texto) {
        return new TransacaoOfx(INICIO.plusDays(4), valor, texto, true);
    }

    private static ExtratoOfx extrato(LocalDate ate, LocalDate saldoEm, Long rendimento,
            List<TransacaoOfx> transacoes) {
        return new ExtratoOfx(INICIO, ate, 100_000L, saldoEm, rendimento, false, transacoes);
    }

    @Test
    void nove_linhas_identicas_tem_nove_chaves_e_a_releitura_da_as_mesmas() {
        var arquivo = extrato(FIM, FIM, null,
                Collections.nCopies(9, saida(-13910, "Pagamento de boleto efetuado - CIDADE")));

        var lido = ExtratoDeContaLido.de(arquivo, PerfilDeExtrato.NUBANK, 7L);

        assertThat(lido.linhas()).extracting(LinhaDeExtrato::chave).hasSize(9).doesNotHaveDuplicates();
        assertThat(ExtratoDeContaLido.de(arquivo, PerfilDeExtrato.GENERICO, 7L).linhas())
                .extracting(LinhaDeExtrato::chave)
                .isEqualTo(lido.linhas().stream().map(LinhaDeExtrato::chave).toList());
    }

    @Test
    void mes_fechado_ganha_a_linha_do_rendimento_e_o_saldo_inicial_e_o_que_sobra() {
        var lido = ExtratoDeContaLido.de(extrato(FIM, FIM, 250L, List.of(saida(-5000, "Padaria"))),
                PerfilDeExtrato.NUBANK, 7L);

        assertThat(lido.saldoInicialCentavos()).isEqualTo(100_000 + 5000 - 250);
        assertThat(lido.linhas().getLast().tipo()).isEqualTo(TipoDeLinhaDeExtrato.RENDIMENTO);
        assertThat(lido.linhas().getLast().data()).isEqualTo(FIM);
        assertThat(lido.rendimentoForaCentavos()).isZero();
    }

    @Test
    void mes_pela_metade_nao_lanca_rendimento_e_diz_quanto_ficou_de_fora() {
        LocalDate meio = INICIO.plusDays(14);
        var lido = ExtratoDeContaLido.de(extrato(meio, meio, 250L, List.of(saida(-5000, "Padaria"))),
                PerfilDeExtrato.NUBANK, 7L);

        assertThat(lido.linhas()).hasSize(1);
        assertThat(lido.rendimentoForaCentavos()).isEqualTo(250);
    }

    @Test
    void saldo_de_outro_dia_nao_serve_para_conferir() {
        var lido = ExtratoDeContaLido.de(
                extrato(FIM, FIM.plusDays(9), null, List.of(saida(-5000, "Padaria"))),
                PerfilDeExtrato.NUBANK, 7L);

        assertThat(lido.saldoFinalCentavos()).isNull();
        assertThat(lido.saldoInicialCentavos()).isNull();
    }

    @Test
    void banco_que_manda_debito_positivo_tem_so_o_debito_corrigido() {
        var lido = ExtratoDeContaLido.de(extrato(FIM, FIM, null, List.of(saida(5000, "Padaria"),
                        new TransacaoOfx(INICIO, 9000, "Deposito", false))),
                PerfilDeExtrato.GENERICO, 7L);

        assertThat(lido.linhas()).extracting(LinhaDeExtrato::valorCentavos)
                .containsExactly(-5000L, 9000L);
    }

    @Test
    void fatura_de_cartao_nao_entra_como_extrato() {
        var fatura = new ExtratoOfx(INICIO, FIM, 0L, FIM, null, true, List.of(saida(-1, "X")));

        assertThatThrownBy(() -> ExtratoDeContaLido.de(fatura, PerfilDeExtrato.NUBANK, 7L))
                .isInstanceOfSatisfying(RegraDeDominioException.class, erro ->
                        assertThat(erro.codigo()).isEqualTo(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO));
    }
}
