package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;

class DocumentoLidoTest {

    private static final LinhaDigitavel LINHA = LinhaDigitavel.de(LinhaDigitavelTest.FICTICIA);
    private static final LocalDate VENCIMENTO = LocalDate.of(2025, 12, 19);
    private static final List<ItemImportado> ITENS = List.of(
            new ItemImportado(1, "Condomínio 12/2025", 50000),
            new ItemImportado(2, "Água", 8000));

    @Test
    void soma_das_linhas_igual_ao_valor_do_documento_e_lido() {
        DocumentoLido lido = conferir(ITENS, List.of(58000L, 58000L));

        assertThat(lido.itens()).containsExactlyElementsOf(ITENS);
        assertThat(lido.valorCentavos()).isEqualTo(58000L);
        assertThat(lido.identidade()).isEqualTo(LINHA.digitos());
    }

    @Test
    void soma_das_linhas_diferente_do_valor_do_documento_e_recusada() {
        List<ItemImportado> faltaUmaLinha = List.of(new ItemImportado(1, "Condomínio", 50000));

        assertRecusado(() -> conferir(faltaUmaLinha, List.of(58000L)));
    }

    @Test
    void total_impresso_diferente_da_linha_digitavel_e_recusado_mesmo_com_a_soma_certa() {
        assertRecusado(() -> conferir(ITENS, List.of(58000L, 57000L)));
    }

    @Test
    void sem_total_impresso_nao_ha_o_que_conferir() {
        assertRecusado(() -> conferir(ITENS, List.of()));
    }

    @Test
    void documento_sem_linha_nao_e_lido() {
        assertRecusado(() -> conferir(List.of(), List.of(58000L)));
    }

    @Test
    void linha_negativa_entra_na_soma_e_e_credito() {
        List<ItemImportado> comDesconto = List.of(
                new ItemImportado(1, "Condomínio", 59000),
                new ItemImportado(2, "Desconto", -1000));

        DocumentoLido lido = conferir(comDesconto, List.of(58000L));

        assertThat(lido.itens().get(1).credito()).isTrue();
        assertThat(lido.itens().get(1).valorSemSinal()).isEqualTo(1000L);
        assertThat(lido.itens().get(0).credito()).isFalse();
    }

    @Test
    void a_tela_recebe_so_os_itens_sem_origem_e_o_valor_ja_lancado() {
        DocumentoLido lido = conferir(ITENS, List.of(58000L));

        assertThat(lido.itensForaDe(Set.of(1))).containsExactly(ITENS.get(1));
        assertThat(lido.valorLancado(Set.of(1))).isEqualTo(50000L);
        assertThat(lido.itensForaDe(Set.of())).isEqualTo(ITENS);
        assertThat(lido.valorLancado(Set.of())).isZero();
    }

    private static DocumentoLido conferir(List<ItemImportado> itens, List<Long> totais) {
        return DocumentoLido.conferido(TipoDeDocumento.BOLETO_CONDOMINIO_NEON, LINHA,
                "09/00000000001-0", "12/2025", VENCIMENTO, itens, totais);
    }

    private static void assertRecusado(Runnable leitura) {
        assertThatThrownBy(leitura::run)
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
    }
}
