package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.HoleriteLido;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class HoleriteGatewayPdfBoxTest {

    private final HoleriteGatewayPdfBox gateway = new HoleriteGatewayPdfBox(new TextoDePdf());
    private final Logger log = (Logger) LoggerFactory.getLogger(HoleriteGatewayPdfBox.class);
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
    void o_holerite_em_pdf_se_le_de_ponta_a_ponta() {
        HoleriteLido lido = gateway.ler(PdfSintetico.comTexto(HoleriteFicticio.padrao().linhas()));

        assertThat(lido.itens()).hasSize(4);
        assertThat(lido.dataPagamento()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(lido.liquido()).isEqualTo(225000L);
        assertThat(registro.list).isEmpty();
    }

    @Test
    void arquivo_que_nao_e_pdf_e_recusado_antes_do_pdfbox() {
        assertRecusado("<html>nao sou pdf</html>".getBytes(StandardCharsets.UTF_8),
                CodigoDeErro.ARQUIVO_INVALIDO);
        assertRecusado(new byte[0], CodigoDeErro.ARQUIVO_INVALIDO);
    }

    @Test
    void pdf_sem_texto_e_ilegivel() {
        assertRecusado(PdfSintetico.semTexto(), CodigoDeErro.PDF_ILEGIVEL);

        assertThat(registro.list).singleElement()
                .extracting(ILoggingEvent::getFormattedMessage)
                .isEqualTo("documento recusado: PDF_ILEGIVEL");
    }

    @Test
    void o_boleto_em_pdf_nao_e_holerite() {
        assertRecusado(PdfSintetico.comTexto(BoletoFicticio.padrao().linhas()),
                CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }

    @Test
    void a_recusa_vai_para_o_log_com_a_referencia_a_data_e_o_motivo_e_mais_nada() {
        byte[] pdf = PdfSintetico.comTexto(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 200 5.000,00"),
                "TOTAIS 5.000,00 2.750,00 2.250,00").linhas());

        assertRecusado(pdf, CodigoDeErro.COMPOSICAO_NAO_CONFERE);

        assertThat(registro.list).singleElement()
                .extracting(ILoggingEvent::getFormattedMessage)
                .isEqualTo("holerite 03/2027 pago em 31/03/2027 recusado: COMPOSICAO_NAO_CONFERE");
    }

    private void assertRecusado(byte[] arquivo, CodigoDeErro codigo) {
        assertThatThrownBy(() -> gateway.ler(arquivo))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo())
                .isEqualTo(codigo);
    }
}
