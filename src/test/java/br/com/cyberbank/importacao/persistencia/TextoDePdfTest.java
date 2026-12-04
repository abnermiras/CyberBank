package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;

class TextoDePdfTest {

    private final TextoDePdf textoDePdf = new TextoDePdf();

    @Test
    void devolve_o_texto_linha_a_linha_na_ordem_do_arquivo() {
        byte[] pdf = PdfSintetico.comTexto(List.of("COMPOSIÇÃO DO BOLETO", "Água 7,0000m³", "72,00"));

        assertThat(textoDePdf.linhas(pdf))
                .map(String::strip)
                .containsSubsequence("COMPOSIÇÃO DO BOLETO", "Água 7,0000m³", "72,00");
    }

    @Test
    void ate_cinco_paginas_se_le() {
        assertThat(textoDePdf.linhas(PdfSintetico.comPaginas(TextoDePdf.PAGINAS_MAXIMAS)))
                .isNotEmpty();
    }

    @Test
    void mais_de_cinco_paginas_e_recusado_antes_da_extracao() {
        assertIlegivel(PdfSintetico.comPaginas(TextoDePdf.PAGINAS_MAXIMAS + 1));
    }

    @Test
    void pdf_com_senha_de_usuario_e_recusado_sem_tentar_senha() {
        assertIlegivel(PdfSintetico.protegido("dono", "usuario"));
    }

    @Test
    void pdf_criptografado_mesmo_sem_senha_de_usuario_e_recusado() {
        assertIlegivel(PdfSintetico.protegido("dono", ""));
    }

    @Test
    void pdf_sem_texto_selecionavel_e_recusado() {
        assertIlegivel(PdfSintetico.semTexto());
    }

    @Test
    void pdf_malformado_e_recusado_sem_derrubar_nada() {
        assertIlegivel("%PDF-1.7 isto nao e um pdf".getBytes(StandardCharsets.US_ASCII));
    }

    private void assertIlegivel(byte[] arquivo) {
        assertThatThrownBy(() -> textoDePdf.linhas(arquivo))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(CodigoDeErro.PDF_ILEGIVEL);
    }
}
