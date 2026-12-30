package br.com.cyberbank.importacao.dominio;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record IdentidadeDeHolerite(
        LocalDate dataPagamento,
        YearMonth referencia,
        long totalVencimentos,
        long totalDescontos) {

    private static final long MAIOR_TOTAL = 999_999_999_999L;
    private static final Pattern FORMATO =
            Pattern.compile("^(\\d{8})(\\d{4})(\\d{2})(\\d{12})(\\d{12})$");

    public IdentidadeDeHolerite {
        if (dataPagamento == null || referencia == null
                || totalVencimentos < 0 || totalVencimentos > MAIOR_TOTAL
                || totalDescontos < 0 || totalDescontos > MAIOR_TOTAL) {
            throw new IllegalArgumentException("identidade de holerite fora do formato");
        }
    }

    public static boolean valida(String digitos) {
        if (digitos == null) {
            return false;
        }
        Matcher partes = FORMATO.matcher(digitos);
        if (!partes.matches()) {
            return false;
        }
        try {
            LocalDate.parse(partes.group(1), DateTimeFormatter.BASIC_ISO_DATE);
            YearMonth.of(Integer.parseInt(partes.group(2)), Integer.parseInt(partes.group(3)));
            return true;
        } catch (DateTimeException formatoInvalido) {
            return false;
        }
    }

    public static IdentidadeDeHolerite de(String digitos) {
        if (!valida(digitos)) {
            throw new IllegalArgumentException("identidade de holerite fora do formato");
        }
        Matcher partes = FORMATO.matcher(digitos);
        partes.matches();
        return new IdentidadeDeHolerite(
                LocalDate.parse(partes.group(1), DateTimeFormatter.BASIC_ISO_DATE),
                YearMonth.of(Integer.parseInt(partes.group(2)), Integer.parseInt(partes.group(3))),
                Long.parseLong(partes.group(4)),
                Long.parseLong(partes.group(5)));
    }

    public long liquidoCentavos() {
        return totalVencimentos - totalDescontos;
    }

    public String mesDeReferencia() {
        return String.format("%02d/%d", referencia.getMonthValue(), referencia.getYear());
    }

    public String digitos() {
        return String.format("%s%04d%02d%012d%012d",
                dataPagamento.format(DateTimeFormatter.BASIC_ISO_DATE),
                referencia.getYear(), referencia.getMonthValue(),
                totalVencimentos, totalDescontos);
    }
}
