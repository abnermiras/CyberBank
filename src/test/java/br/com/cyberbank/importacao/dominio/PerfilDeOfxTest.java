package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PerfilDeOfxTest {

    @Test
    void o_perfil_generico_reconhece_as_formas_de_parcela() {
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("Loja Y - Parcela 2/5"))
                .contains(new ParcelaLida(2, 5, "Loja Y"));
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("LOJA Y PARC 03/06"))
                .contains(new ParcelaLida(3, 6, "LOJA Y"));
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("LOJA Y PARC.03/06"))
                .contains(new ParcelaLida(3, 6, "LOJA Y"));
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("LOJA Y 04/10"))
                .contains(new ParcelaLida(4, 10, "LOJA Y"));
    }

    @Test
    void numero_maior_que_o_total_ou_total_menor_que_dois_nao_e_parcela() {
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("Academia 24/7")).isEmpty();
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("Loja 1/1")).isEmpty();
        assertThat(PerfilDeOfx.GENERICO.parcelaEm("Padaria Central")).isEmpty();
    }

    @Test
    void o_nubank_so_reconhece_o_formato_dele() {
        assertThat(PerfilDeOfx.NUBANK.parcelaEm("EBW*NuViagens - NuPay - Parcela 3/6"))
                .contains(new ParcelaLida(3, 6, "EBW*NuViagens - NuPay"));
        assertThat(PerfilDeOfx.NUBANK.parcelaEm("LOJA Y PARC 03/06")).isEmpty();
    }

    @Test
    void pagamento_e_credito_com_o_texto_do_perfil_e_debito_nunca_e() {
        assertThat(PerfilDeOfx.NUBANK.ehPagamento("Pagamento recebido", 30000)).isTrue();
        assertThat(PerfilDeOfx.NUBANK.ehPagamento("Pagamento recebido", -30000)).isFalse();
        assertThat(PerfilDeOfx.NUBANK.ehPagamento("IOF de volta de Loja", 175)).isFalse();
        assertThat(PerfilDeOfx.GENERICO.ehPagamento("PGTO DEBITO CONTA", 30000)).isTrue();
        assertThat(PerfilDeOfx.GENERICO.ehPagamento("Pagamento de fatura", 30000)).isTrue();
        assertThat(PerfilDeOfx.GENERICO.ehPagamento("Estorno de compra", 30000)).isFalse();
    }
}
