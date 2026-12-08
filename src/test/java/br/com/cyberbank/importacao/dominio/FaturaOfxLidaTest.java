package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import br.com.cyberbank.importacao.dominio.ConferenciaDaFatura.Por;
import br.com.cyberbank.importacao.dominio.ConferenciaDaFatura.Situacao;

import org.junit.jupiter.api.Test;

class FaturaOfxLidaTest {

    private static final Long CONTA = 4L;

    private static TransacaoOfx debito(int dia, long centavos, String descricao) {
        return new TransacaoOfx(LocalDate.of(2027, 3, dia), centavos, descricao, true);
    }

    private static TransacaoOfx credito(int dia, long centavos, String descricao) {
        return new TransacaoOfx(LocalDate.of(2027, 3, dia), centavos, descricao, false);
    }

    private static ExtratoOfx extrato(Long saldo, TransacaoOfx... transacoes) {
        return new ExtratoOfx(LocalDate.of(2027, 2, 11), LocalDate.of(2027, 3, 11), saldo,
                List.of(transacoes));
    }

    private static final TransacaoOfx PADARIA = debito(5, -5000, "Padaria  Central");
    private static final TransacaoOfx IOF = debito(5, -175, "IOF de \"Loja X\"");
    private static final TransacaoOfx PAGAMENTO = credito(1, 30000, "Pagamento recebido");
    private static final TransacaoOfx PARCELA = debito(11, -20000, "Loja Y - Parcela 2/5");

    @Test
    void soma_sem_o_pagamento_igual_ao_saldo_do_arquivo_confere_pelo_arquivo() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(-25175L, PADARIA, IOF, PAGAMENTO, PARCELA),
                PerfilDeOfx.NUBANK, CONTA, null);

        assertThat(lida.conferencia().situacao()).isEqualTo(Situacao.CONFERIDA);
        assertThat(lida.conferencia().por()).isEqualTo(Por.ARQUIVO);
        assertThat(lida.conferencia().totalCentavos()).isEqualTo(25175L);
        assertThat(lida.itens()).extracting(LinhaDeFaturaOfx::descricao,
                        LinhaDeFaturaOfx::valorCentavos)
                .containsExactly(tuple("Padaria Central", -5000L),
                        tuple("IOF de \"Loja X\"", -175L), tuple("Loja Y - Parcela 2/5", -20000L));
    }

    @Test
    void o_pagamento_da_fatura_anterior_nao_e_item_e_volta_como_informacao() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(-25175L, PADARIA, IOF, PAGAMENTO, PARCELA),
                PerfilDeOfx.NUBANK, CONTA, null);

        assertThat(lida.pagamentos()).extracting(PagamentoLido::valorCentavos).containsExactly(30000L);
    }

    @Test
    void sem_saldo_e_sem_total_digitado_pede_o_total_e_nao_devolve_item() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(null, PADARIA, IOF),
                PerfilDeOfx.GENERICO, CONTA, null);

        assertThat(lida.conferencia().situacao()).isEqualTo(Situacao.TOTAL_NECESSARIO);
        assertThat(lida.conferencia().somaLidaCentavos()).isEqualTo(5175L);
        assertThat(lida.itens()).isEmpty();
        assertThat(lida.pagamentos()).isEmpty();
    }

    @Test
    void saldo_que_nao_bate_com_total_digitado_que_bate_confere_pelo_usuario() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(-99999L, PADARIA, IOF),
                PerfilDeOfx.GENERICO, CONTA, 5175L);

        assertThat(lida.conferencia().situacao()).isEqualTo(Situacao.CONFERIDA);
        assertThat(lida.conferencia().por()).isEqualTo(Por.USUARIO);
        assertThat(lida.itens()).hasSize(2);
    }

    @Test
    void total_digitado_que_nao_bate_nao_confere_e_nao_devolve_item() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(null, PADARIA, IOF),
                PerfilDeOfx.GENERICO, CONTA, 5000L);

        assertThat(lida.conferencia().situacao()).isEqualTo(Situacao.NAO_CONFERE);
        assertThat(lida.itens()).isEmpty();
    }

    @Test
    void a_parcela_traz_numero_total_e_texto_base() {
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(-20000L, PARCELA), PerfilDeOfx.NUBANK,
                CONTA, null);

        assertThat(lida.itens().getFirst().parcela()).isEqualTo(new ParcelaLida(2, 5, "Loja Y"));
        assertThat(lida.itens().getFirst().compra()).hasSize(32);
    }

    @Test
    void a_mesma_compra_parcelada_em_outro_mes_tem_a_mesma_chave_de_compra_e_outra_chave_de_linha() {
        TransacaoOfx seguinte = new TransacaoOfx(LocalDate.of(2027, 4, 11), -20000,
                "Loja Y - Parcela 3/5", true);
        LinhaDeFaturaOfx marco = FaturaOfxLida.de(extrato(-20000L, PARCELA), PerfilDeOfx.NUBANK,
                CONTA, null).itens().getFirst();
        LinhaDeFaturaOfx abril = FaturaOfxLida.de(extrato(-20000L, seguinte), PerfilDeOfx.NUBANK,
                CONTA, null).itens().getFirst();

        assertThat(abril.compra()).isEqualTo(marco.compra());
        assertThat(abril.chave()).isNotEqualTo(marco.chave());
    }

    @Test
    void a_chave_nao_muda_quando_a_fatura_em_andamento_volta_com_linhas_novas() {
        LinhaDeFaturaOfx antes = FaturaOfxLida.de(extrato(-5000L, PADARIA), PerfilDeOfx.NUBANK,
                CONTA, null).itens().getFirst();
        List<LinhaDeFaturaOfx> depois = FaturaOfxLida.de(extrato(-5175L, IOF, PADARIA),
                PerfilDeOfx.NUBANK, CONTA, null).itens();

        assertThat(depois).extracting(LinhaDeFaturaOfx::chave).contains(antes.chave());
    }

    @Test
    void duas_linhas_iguais_no_mesmo_dia_sao_duas_chaves_e_o_espaco_nao_conta() {
        TransacaoOfx corrida = debito(2, -1599, "Uber - NuPay");
        TransacaoOfx outraCorrida = debito(2, -1599, "Uber  -  NuPay");
        List<LinhaDeFaturaOfx> itens = FaturaOfxLida.de(extrato(-3198L, corrida, outraCorrida),
                PerfilDeOfx.NUBANK, CONTA, null).itens();

        assertThat(itens.get(0).chave()).isNotEqualTo(itens.get(1).chave());
    }

    @Test
    void a_chave_depende_do_cartao() {
        String num = FaturaOfxLida.de(extrato(-5000L, PADARIA), PerfilDeOfx.NUBANK, 4L, null)
                .itens().getFirst().chave();
        String noutro = FaturaOfxLida.de(extrato(-5000L, PADARIA), PerfilDeOfx.NUBANK, 5L, null)
                .itens().getFirst().chave();

        assertThat(num).isNotEqualTo(noutro);
    }

    @Test
    void banco_que_manda_a_compra_positiva_tem_o_sinal_invertido_no_perfil_generico() {
        List<TransacaoOfx> invertidas = new ArrayList<>(List.of(
                debito(5, 5000, "Padaria"), debito(6, 175, "IOF"),
                credito(7, -1000, "Estorno")));
        FaturaOfxLida lida = FaturaOfxLida.de(new ExtratoOfx(null, null, 4175L, invertidas),
                PerfilDeOfx.GENERICO, CONTA, null);

        assertThat(lida.conferencia().conferida()).isTrue();
        assertThat(lida.itens()).extracting(LinhaDeFaturaOfx::valorCentavos)
                .containsExactly(-5000L, -175L, 1000L);
    }

    @Test
    void credito_que_nao_e_pagamento_entra_na_soma_como_item() {
        TransacaoOfx ajuste = credito(5, 2014, "Ajuste a crédito");
        TransacaoOfx iofDeVolta = credito(5, 175, "IOF de volta de Loja X");
        FaturaOfxLida lida = FaturaOfxLida.de(extrato(-2811L, PADARIA, ajuste, iofDeVolta),
                PerfilDeOfx.NUBANK, CONTA, null);

        assertThat(lida.conferencia().conferida()).isTrue();
        assertThat(lida.itens()).hasSize(3);
    }
}
