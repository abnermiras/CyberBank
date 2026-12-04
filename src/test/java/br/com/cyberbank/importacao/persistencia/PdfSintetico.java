package br.com.cyberbank.importacao.persistencia;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

public final class PdfSintetico {

    private PdfSintetico() {
    }

    public static byte[] comTexto(List<String> linhas) {
        return gerar(linhas, 1, null);
    }

    public static byte[] comPaginas(int paginas) {
        return gerar(List.of("pagina"), paginas, null);
    }

    public static byte[] semTexto() {
        return gerar(List.of(), 1, null);
    }

    public static byte[] protegido(String senhaDoDono, String senhaDoUsuario) {
        return gerar(List.of("protegido"), 1,
                new StandardProtectionPolicy(senhaDoDono, senhaDoUsuario, new AccessPermission()));
    }

    private static byte[] gerar(List<String> linhas, int paginas, StandardProtectionPolicy protecao) {
        try (PDDocument documento = new PDDocument()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int i = 0; i < paginas; i++) {
                PDPage pagina = new PDPage();
                documento.addPage(pagina);
                if (linhas.isEmpty()) {
                    continue;
                }
                try (PDPageContentStream conteudo = new PDPageContentStream(documento, pagina)) {
                    conteudo.beginText();
                    conteudo.setFont(fonte, 8);
                    conteudo.newLineAtOffset(40, 760);
                    for (String linha : linhas) {
                        conteudo.showText(linha);
                        conteudo.newLineAtOffset(0, -10);
                    }
                    conteudo.endText();
                }
            }
            if (protecao != null) {
                documento.protect(protecao);
            }
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            documento.save(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
