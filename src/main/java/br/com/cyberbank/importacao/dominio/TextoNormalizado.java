package br.com.cyberbank.importacao.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;

public final class TextoNormalizado {

    private static final int BYTES_DA_CHAVE = 16;

    private TextoNormalizado() {
    }

    public static String de(String texto) {
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    public static String semEspacoDuplicado(String texto) {
        return texto.replaceAll("\\s+", " ").trim();
    }

    public static String chave(Object... partes) {
        StringBuilder junto = new StringBuilder();
        for (Object parte : partes) {
            junto.append(parte).append('|');
        }
        try {
            byte[] resumo = MessageDigest.getInstance("SHA-256")
                    .digest(junto.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumo, 0, BYTES_DA_CHAVE);
        } catch (NoSuchAlgorithmException impossivel) {
            throw new IllegalStateException(impossivel);
        }
    }
}
