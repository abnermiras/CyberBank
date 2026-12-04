package br.com.cyberbank.importacao.persistencia;

import java.io.IOException;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
class TextoDePdf {

    static final int PAGINAS_MAXIMAS = 5;

    List<String> linhas(byte[] arquivo) {
        try (PDDocument documento = Loader.loadPDF(arquivo, "", null, null,
                IOUtils.createMemoryOnlyStreamCache())) {

            if (documento.isEncrypted() || documento.getNumberOfPages() > PAGINAS_MAXIMAS) {
                throw new RegraDeDominioException(CodigoDeErro.PDF_ILEGIVEL);
            }

            String texto = new PDFTextStripper().getText(documento);
            if (texto.isBlank()) {
                throw new RegraDeDominioException(CodigoDeErro.PDF_ILEGIVEL);
            }
            return List.of(texto.split("\\R"));

        } catch (RegraDeDominioException recusa) {
            throw recusa;
        } catch (IOException | RuntimeException falhaDoLeitor) {
            throw new RegraDeDominioException(CodigoDeErro.PDF_ILEGIVEL);
        }
    }
}
