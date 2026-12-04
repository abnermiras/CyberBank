package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.ItemImportado;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.junit.jupiter.api.Test;

class ComposicaoNeonTest {

    private static final LocalDate HOJE = LocalDate.of(2025, 12, 4);

    @Test
    void cada_linha_do_quadro_vira_um_item_na_ordem_do_documento() {
        DocumentoLido lido = ler(BoletoFicticio.padrao());

        assertThat(lido.itens())
                .extracting(ItemImportado::linha, ItemImportado::descricao,
                        ItemImportado::valorCentavos)
                .containsExactly(
                        tuple(1, "Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0", 8000L),
                        tuple(2, "Condomínio 12/2025", 40000L),
                        tuple(3, "Fundo de reserva 12/2025", 2000L),
                        tuple(4, "Tx.Leitura 12/2025", 800L),
                        tuple(5, "Água 7,0000m³ (Leit.200,0000-207,0000)", 7200L));
    }

    @Test
    void vencimento_identidade_competencia_e_nosso_numero_vem_do_documento() {
        DocumentoLido lido = ler(BoletoFicticio.padrao());

        assertThat(lido.tipo()).isEqualTo(TipoDeDocumento.BOLETO_CONDOMINIO_NEON);
        assertThat(lido.vencimento()).isEqualTo(LocalDate.of(2025, 12, 19));
        assertThat(lido.identidade()).isEqualTo(
                BoletoFicticio.LINHA_DIGITAVEL.replaceAll("\\D", ""));
        assertThat(lido.competencia()).isEqualTo("12/2025");
        assertThat(lido.nossoNumero()).isEqualTo("09/00000000001-0");
        assertThat(lido.valorCentavos()).isEqualTo(58000L);
    }

    @Test
    void o_bloco_internet_nunca_vira_item() {
        assertThat(ler(BoletoFicticio.padrao()).itens())
                .extracting(ItemImportado::descricao)
                .noneMatch(descricao -> descricao.contains("Senha")
                        || descricao.contains("Usuário"));
    }

    @Test
    void a_ordem_das_linhas_muda_de_um_mes_para_outro_e_a_leitura_acompanha() {
        DocumentoLido lido = ler(BoletoFicticio.padrao().comLinhas(
                List.of("Fundo de reserva 12/2025", "Água 7,0000m³", "Condomínio 12/2025",
                        "Tx.Leitura 12/2025", "Gás 5,0000m³"),
                List.of("20,00", "72,00", "400,00", "8,00", "80,00"), "580,00"));

        assertThat(lido.itens())
                .extracting(ItemImportado::descricao, ItemImportado::valorCentavos)
                .containsExactly(
                        tuple("Fundo de reserva 12/2025", 2000L),
                        tuple("Água 7,0000m³", 7200L),
                        tuple("Condomínio 12/2025", 40000L),
                        tuple("Tx.Leitura 12/2025", 800L),
                        tuple("Gás 5,0000m³", 8000L));
    }

    @Test
    void bloco_opcional_depois_do_quadro_nao_entra_na_leitura() {
        DocumentoLido lido = ler(BoletoFicticio.padrao().comBlocoDepoisDoQuadro(List.of(
                "MENSAGEM IMPORTANTE", "Prezados Condôminos.", "100,00", "Att")));

        assertThat(lido.itens()).hasSize(5);
    }

    @Test
    void uma_copia_so_dos_valores_tambem_se_le() {
        assertThat(ler(BoletoFicticio.padrao().semSegundaCopia()).itens()).hasSize(5);
    }

    @Test
    void espaco_duplicado_na_descricao_e_normalizado() {
        DocumentoLido lido = ler(BoletoFicticio.padrao().comLinhas(
                List.of("Condomínio   12/2025", "Água"), List.of("500,00", "80,00"), "580,00"));

        assertThat(lido.itens().get(0).descricao()).isEqualTo("Condomínio 12/2025");
    }

    @Test
    void linha_de_valor_negativo_vira_item_de_credito() {
        DocumentoLido lido = ler(BoletoFicticio.padrao().comLinhas(
                List.of("Condomínio 12/2025", "Desconto pontualidade"),
                List.of("590,00", "-10,00"), "580,00"));

        assertThat(lido.itens().get(1).valorCentavos()).isEqualTo(-1000L);
        assertThat(lido.itens().get(1).credito()).isTrue();
    }

    @Test
    void valor_com_separador_de_milhar_se_le_em_centavos() {
        DocumentoLido lido = ler(BoletoFicticio.padrao()
                .comLinhas(List.of("Chamada extra", "Desconto"),
                        List.of("1.080,00", "-500,00"), "580,00"));

        assertThat(lido.itens().get(0).valorCentavos()).isEqualTo(108000L);
    }

    @Test
    void soma_das_linhas_diferente_do_total_e_recusada() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().comLinhas(
                List.of("Condomínio", "Água"), List.of("500,00", "70,00"), "570,00"));
    }

    @Test
    void linha_sem_valor_e_recusada() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().comLinhas(
                List.of("Condomínio", "Água", "Linha sem valor"),
                List.of("500,00", "80,00"), "580,00"));
    }

    @Test
    void duas_copias_diferentes_dos_valores_sao_recusadas() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().comSegundaCopia(
                List.of("80,00", "400,00", "20,00", "8,00", "70,00", "580,00")));
    }

    @Test
    void quadro_sem_a_linha_total_e_recusado() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().semFimDoQuadro());
    }

    @Test
    void valor_do_cabecalho_diferente_do_documento_e_recusado() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().comValorDoCabecalho("581,00"));
    }

    @Test
    void valor_do_documento_impresso_diferente_e_recusado() {
        assertComposicaoNaoConfere(BoletoFicticio.padrao().comValorDoDocumento("579,00"));
    }

    @Test
    void documento_sem_a_marca_da_administradora_e_de_outro_tipo() {
        assertOutroTipo(BoletoFicticio.padrao().semMarca());
    }

    @Test
    void documento_sem_o_quadro_da_composicao_e_de_outro_tipo() {
        assertOutroTipo(BoletoFicticio.padrao().semQuadro());
    }

    @Test
    void documento_sem_linha_digitavel_e_de_outro_tipo() {
        assertOutroTipo(BoletoFicticio.padrao().comLinhaDigitavel("sem linha digitavel"));
    }

    @Test
    void linha_digitavel_com_digito_errado_e_de_outro_tipo() {
        assertOutroTipo(BoletoFicticio.padrao().comLinhaDigitavel(
                "23791.23454  67890.123457  67890.123457  6  13000000058000"));
    }

    @Test
    void o_nosso_numero_se_acha_mesmo_quando_a_leitura_falha() {
        List<String> linhas = BoletoFicticio.padrao().semQuadro().linhas();

        assertThat(ComposicaoNeon.nossoNumeroEm(linhas)).contains("09/00000000001-0");
        assertThat(ComposicaoNeon.nossoNumeroEm(List.of("texto qualquer"))).isEmpty();
    }

    private static DocumentoLido ler(BoletoFicticio boleto) {
        return ComposicaoNeon.ler(boleto.linhas(), HOJE);
    }

    private static void assertComposicaoNaoConfere(BoletoFicticio boleto) {
        assertRecusado(boleto, CodigoDeErro.COMPOSICAO_NAO_CONFERE);
    }

    private static void assertOutroTipo(BoletoFicticio boleto) {
        assertRecusado(boleto, CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }

    private static void assertRecusado(BoletoFicticio boleto, CodigoDeErro codigo) {
        assertThatThrownBy(() -> ler(boleto))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(codigo);
    }
}
