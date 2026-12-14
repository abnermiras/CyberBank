package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PerfilDeExtratoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Transferência enviada pelo Pix - FULANA DE TAL - •••.111.222-•• - BCO X S.A. (0001) Agência: 1 Conta: 9-0 | FULANA DE TAL | PIX",
        "Transferência enviada pelo Pix - CLUBE - SECAO SUL - 11.222.333/0001-44 - BCO X S.A. (0001) Agência: 1 Conta: 9-0 | CLUBE - SECAO SUL | PIX",
        "Transferência enviada pelo Pix - BELTRANO (Transferência enviada) | BELTRANO | PIX",
        "Transferência Recebida - SICRANO - •••.111.222-•• - BCO Y (0002) Agência: 1 Conta: 8-1 | SICRANO | TED",
        "Pagamento de boleto efetuado - PREDIO AZUL | PREDIO AZUL | BOLETO",
        "Débito em conta - Pagamento de contas do Orgao | Pagamento de contas do Orgao | DEBITO",
        "Aplicação Fundo - Reserva X - Resp. Ltda | Aplicação Fundo - Reserva X - Resp. Ltda | "
    })
    void nubank_fica_so_com_o_nome_e_deduz_o_meio(String lida, String limpa, MeioDoExtrato meio) {
        assertThat(PerfilDeExtrato.NUBANK.descricaoLimpa(lida)).isEqualTo(limpa);
        assertThat(PerfilDeExtrato.NUBANK.meioDe(lida)).isEqualTo(meio);
    }

    @Test
    void so_a_saida_com_texto_de_fatura_e_pagamento_de_fatura() {
        assertThat(PerfilDeExtrato.NUBANK.ehPagamentoDeFatura("Pagamento de fatura", -100)).isTrue();
        assertThat(PerfilDeExtrato.GENERICO.ehPagamentoDeFatura("PAGTO FATURA CARTAO", -100)).isTrue();
        assertThat(PerfilDeExtrato.NUBANK.ehPagamentoDeFatura("Pagamento de fatura", 100)).isFalse();
        assertThat(PerfilDeExtrato.NUBANK.ehPagamentoDeFatura(
                "Pagamento de boleto efetuado - X", -100)).isFalse();
    }
}
