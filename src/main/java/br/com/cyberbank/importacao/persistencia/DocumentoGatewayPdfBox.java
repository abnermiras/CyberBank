package br.com.cyberbank.importacao.persistencia;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.importacao.dominio.DocumentoGateway;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DocumentoGatewayPdfBox implements DocumentoGateway {

    static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;

    private static final byte[] ASSINATURA_DE_PDF = "%PDF".getBytes(StandardCharsets.US_ASCII);
    private static final Logger log = LoggerFactory.getLogger(DocumentoGatewayPdfBox.class);

    private final TextoDePdf textoDePdf;
    private final DiaLocal diaLocal;

    DocumentoGatewayPdfBox(TextoDePdf textoDePdf, DiaLocal diaLocal) {
        this.textoDePdf = textoDePdf;
        this.diaLocal = diaLocal;
    }

    @Override
    public DocumentoLido ler(TipoDeDocumento tipo, byte[] arquivo) {
        if (!pareceUmPdfAceitavel(arquivo)) {
            log.info("documento recusado: {}", CodigoDeErro.ARQUIVO_INVALIDO);
            throw new RegraDeDominioException(CodigoDeErro.ARQUIVO_INVALIDO);
        }

        List<String> linhas = List.of();
        try {
            linhas = textoDePdf.linhas(arquivo);
            return switch (tipo) {
                case BOLETO_CONDOMINIO_NEON -> ComposicaoNeon.ler(linhas, diaLocal.hoje());
                case HOLERITE, OFX_CARTAO, OFX_CONTA -> throw new RegraDeDominioException(
                        CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
            };
        } catch (RegraDeDominioException recusa) {
            ComposicaoNeon.nossoNumeroEm(linhas).ifPresentOrElse(
                    nossoNumero -> log.info("boleto {} recusado: {}", nossoNumero, recusa.codigo()),
                    () -> log.info("documento recusado: {}", recusa.codigo()));
            throw recusa;
        }
    }

    static boolean pareceUmPdfAceitavel(byte[] arquivo) {
        return arquivo != null
                && arquivo.length >= ASSINATURA_DE_PDF.length
                && arquivo.length <= TAMANHO_MAXIMO
                && Arrays.equals(arquivo, 0, ASSINATURA_DE_PDF.length,
                        ASSINATURA_DE_PDF, 0, ASSINATURA_DE_PDF.length);
    }
}
