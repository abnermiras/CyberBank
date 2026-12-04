package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class DocumentoGatewayPdfBoxTest {

    private static final DiaLocal HOJE = new DiaLocal(
            Clock.fixed(Instant.parse("2025-12-04T15:00:00Z"), ZoneOffset.UTC));

    private final DocumentoGatewayPdfBox gateway =
            new DocumentoGatewayPdfBox(new TextoDePdf(), HOJE);
    private final Logger log = (Logger) LoggerFactory.getLogger(DocumentoGatewayPdfBox.class);
    private final ListAppender<ILoggingEvent> registro = new ListAppender<>();

    @BeforeEach
    void escutarOLog() {
        registro.start();
        log.addAppender(registro);
    }

    @AfterEach
    void pararDeEscutar() {
        log.detachAppender(registro);
    }

    @Test
    void o_boleto_em_pdf_se_le_de_ponta_a_ponta() {
        byte[] pdf = PdfSintetico.comTexto(BoletoFicticio.padrao().linhas());

        DocumentoLido lido = gateway.ler(TipoDeDocumento.BOLETO_CONDOMINIO_NEON, pdf);

        assertThat(lido.itens()).hasSize(5);
        assertThat(lido.valorCentavos()).isEqualTo(58000L);
        assertThat(lido.vencimento()).isEqualTo(LocalDate.of(2025, 12, 19));
    }

    @Test
    void arquivo_que_nao_comeca_com_a_assinatura_de_pdf_e_recusado_antes_do_pdfbox() {
        assertRecusado("<html>nao sou pdf</html>".getBytes(StandardCharsets.UTF_8),
                CodigoDeErro.ARQUIVO_INVALIDO);
    }

    @Test
    void arquivo_vazio_e_recusado() {
        assertRecusado(new byte[0], CodigoDeErro.ARQUIVO_INVALIDO);
    }

    @Test
    void arquivo_acima_de_dois_megabytes_e_recusado_antes_do_pdfbox() {
        byte[] grande = new byte[DocumentoGatewayPdfBox.TAMANHO_MAXIMO + 1];
        Arrays.fill(grande, (byte) ' ');
        System.arraycopy("%PDF".getBytes(StandardCharsets.US_ASCII), 0, grande, 0, 4);

        assertRecusado(grande, CodigoDeErro.ARQUIVO_INVALIDO);
    }

    @Test
    void a_recusa_vai_para_o_log_com_o_nosso_numero_e_o_motivo_e_mais_nada() {
        byte[] pdf = PdfSintetico.comTexto(
                BoletoFicticio.padrao().comValorDoCabecalho("581,00").linhas());

        assertRecusado(pdf, CodigoDeErro.COMPOSICAO_NAO_CONFERE);

        assertThat(registro.list).singleElement()
                .extracting(ILoggingEvent::getFormattedMessage)
                .isEqualTo("boleto 09/00000000001-0 recusado: COMPOSICAO_NAO_CONFERE");
    }

    @Test
    void recusa_antes_de_achar_o_nosso_numero_leva_so_o_motivo() {
        assertRecusado(PdfSintetico.semTexto(), CodigoDeErro.PDF_ILEGIVEL);

        assertThat(registro.list).singleElement()
                .extracting(ILoggingEvent::getFormattedMessage)
                .isEqualTo("documento recusado: PDF_ILEGIVEL");
    }

    @Test
    void leitura_que_confere_nao_escreve_nada_no_log() {
        gateway.ler(TipoDeDocumento.BOLETO_CONDOMINIO_NEON,
                PdfSintetico.comTexto(BoletoFicticio.padrao().linhas()));

        assertThat(registro.list).isEmpty();
    }

    private void assertRecusado(byte[] arquivo, CodigoDeErro codigo) {
        assertThatThrownBy(() -> gateway.ler(TipoDeDocumento.BOLETO_CONDOMINIO_NEON, arquivo))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(codigo);
    }
}
