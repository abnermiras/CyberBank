package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.ExtratoOfx;
import br.com.cyberbank.importacao.dominio.TransacaoOfx;

import org.junit.jupiter.api.Test;

class LeitorDeOfxTest {

    private final LeitorDeOfx leitor = new LeitorDeOfx();

    @Test
    void sgml_sem_tag_de_fechamento_vira_uma_transacao_por_stmttrn_na_ordem_do_arquivo() {
        ExtratoOfx extrato = leitor.ler(OfxFicticio.padrao().bytes(StandardCharsets.US_ASCII));

        assertThat(extrato.transacoes())
                .extracting(TransacaoOfx::data, TransacaoOfx::valorCentavos,
                        TransacaoOfx::descricao, TransacaoOfx::debito)
                .containsExactly(
                        tuple(LocalDate.of(2027, 3, 5), -5000L, "Padaria Central", true),
                        tuple(LocalDate.of(2027, 3, 5), -175L, "IOF de \"Loja X\"", true),
                        tuple(LocalDate.of(2027, 2, 20), 30000L, "Pagamento recebido", false),
                        tuple(LocalDate.of(2027, 2, 11), -20000L, "Loja Y - Parcela 2/5", true));
    }

    @Test
    void extrato_de_conta_traz_o_rendimento_e_o_dia_do_saldo_e_a_fatura_se_diz_de_cartao() {
        ExtratoOfx conta = leitor.ler(OfxFicticio.vazio().periodo("20270101", "20270131")
                .com("DEBIT", "20270110", "-10.00", "a", "Padaria")
                .saldo("990.50").rendimento("0.50").daConta());

        assertThat(conta.deCartao()).isFalse();
        assertThat(conta.saldoCentavos()).isEqualTo(99050L);
        assertThat(conta.saldoEm()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(conta.rendimentoCentavos()).isEqualTo(50L);

        ExtratoOfx cartao = leitor.ler(OfxFicticio.padrao().bytes(StandardCharsets.US_ASCII));
        assertThat(cartao.deCartao()).isTrue();
        assertThat(cartao.rendimentoCentavos()).isNull();
    }

    @Test
    void periodo_e_saldo_vem_do_banktranlist_e_do_ledgerbal() {
        ExtratoOfx extrato = leitor.ler(OfxFicticio.padrao().bytes(StandardCharsets.US_ASCII));

        assertThat(extrato.de()).isEqualTo(LocalDate.of(2027, 2, 11));
        assertThat(extrato.ate()).isEqualTo(LocalDate.of(2027, 3, 11));
        assertThat(extrato.saldoCentavos()).isEqualTo(-25175L);
    }

    @Test
    void xml_de_ofx_2_com_tag_fechada_e_entidade_le_igual_ao_sgml() {
        ExtratoOfx extrato = leitor.ler(OfxFicticio.padrao().xml()
                .getBytes(StandardCharsets.UTF_8));

        assertThat(extrato.transacoes()).hasSize(4);
        assertThat(extrato.transacoes().get(1).descricao()).isEqualTo("IOF de \"Loja X\"");
        assertThat(extrato.saldoCentavos()).isEqualTo(-25175L);
    }

    @Test
    void utf8_que_o_cabecalho_chama_de_1252_le_como_utf8() {
        byte[] arquivo = OfxFicticio.vazio().com("CREDIT", "20270301", "10.00", "x", "Ajuste a crédito")
                .saldo("10.00").bytes(StandardCharsets.UTF_8);

        assertThat(leitor.ler(arquivo).transacoes().getFirst().descricao())
                .isEqualTo("Ajuste a crédito");
    }

    @Test
    void arquivo_em_1252_de_verdade_le_pelo_cabecalho() {
        byte[] arquivo = OfxFicticio.vazio().com("DEBIT", "20270301", "-10.00", "x", "Café São João")
                .saldo("-10.00").bytes(Charset.forName("windows-1252"));

        assertThat(leitor.ler(arquivo).transacoes().getFirst().descricao())
                .isEqualTo("Café São João");
    }

    @Test
    void valor_com_virgula_decimal_e_com_milhar_le_em_centavos() {
        assertThat(LeitorDeOfx.centavos("-12,34")).isEqualTo(-1234L);
        assertThat(LeitorDeOfx.centavos("1.234,56")).isEqualTo(123456L);
        assertThat(LeitorDeOfx.centavos("1234.5")).isEqualTo(123450L);
    }

    @Test
    void sem_ledgerbal_o_saldo_fica_desconhecido() {
        byte[] arquivo = OfxFicticio.padrao().saldo(null).bytes(StandardCharsets.US_ASCII);

        assertThat(leitor.ler(arquivo).saldoCentavos()).isNull();
    }

    @Test
    void vazio_grande_demais_ou_que_nao_e_ofx_e_recusado() {
        assertRecusado(new byte[0]);
        assertRecusado(new byte[LeitorDeOfx.TAMANHO_MAXIMO + 1]);
        assertRecusado("%PDF-1.7 qualquer coisa".getBytes(StandardCharsets.US_ASCII));
        assertRecusado(OfxFicticio.vazio().bytes(StandardCharsets.US_ASCII));
    }

    @Test
    void data_ou_valor_ilegivel_recusa_o_arquivo_inteiro() {
        assertRecusado(OfxFicticio.vazio().com("DEBIT", "2027xx01", "-1.00", "x", "A")
                .bytes(StandardCharsets.US_ASCII));
        assertRecusado(OfxFicticio.vazio().com("DEBIT", "20270301", "-1.001", "x", "A")
                .bytes(StandardCharsets.US_ASCII));
        assertRecusado(OfxFicticio.vazio().com("DEBIT", "20270301", "abc", "x", "A")
                .bytes(StandardCharsets.US_ASCII));
    }

    private void assertRecusado(byte[] arquivo) {
        assertThatThrownBy(() -> leitor.ler(arquivo))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(erro -> ((RegraDeDominioException) erro).codigo())
                .isEqualTo(CodigoDeErro.OFX_INVALIDO);
    }
}
