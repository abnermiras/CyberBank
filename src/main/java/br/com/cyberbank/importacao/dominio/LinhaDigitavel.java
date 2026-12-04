package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

public record LinhaDigitavel(String digitos) {

    private static final int TAMANHO = 47;
    private static final LocalDate BASE_DO_PRIMEIRO_CICLO = LocalDate.of(1997, 10, 7);
    private static final LocalDate INICIO_DO_SEGUNDO_CICLO = LocalDate.of(2025, 2, 22);
    private static final int FATOR_DO_INICIO_DO_SEGUNDO_CICLO = 1000;

    public static LinhaDigitavel de(String texto) {
        if (!valida(texto)) {
            throw new RegraDeDominioException(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
        }
        return new LinhaDigitavel(soDigitos(texto));
    }

    public static boolean valida(String texto) {
        String digitos = soDigitos(texto);
        return digitos.length() == TAMANHO
                && modulo10(digitos.substring(0, 9)) == digito(digitos, 9)
                && modulo10(digitos.substring(10, 20)) == digito(digitos, 20)
                && modulo10(digitos.substring(21, 31)) == digito(digitos, 31)
                && modulo11(codigoDeBarrasSemDigito(digitos)) == digito(digitos, 32)
                && fator(digitos) != 0;
    }

    private static String soDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    public long valorCentavos() {
        return Long.parseLong(digitos.substring(37, 47));
    }

    public LocalDate vencimento(LocalDate referencia) {
        int fator = fator(digitos);
        LocalDate noPrimeiroCiclo = BASE_DO_PRIMEIRO_CICLO.plusDays(fator);
        if (fator < FATOR_DO_INICIO_DO_SEGUNDO_CICLO) {
            return noPrimeiroCiclo;
        }
        LocalDate noSegundoCiclo = INICIO_DO_SEGUNDO_CICLO
                .plusDays(fator - FATOR_DO_INICIO_DO_SEGUNDO_CICLO);
        long distanciaDoPrimeiro = Math.abs(ChronoUnit.DAYS.between(referencia, noPrimeiroCiclo));
        long distanciaDoSegundo = Math.abs(ChronoUnit.DAYS.between(referencia, noSegundoCiclo));
        return distanciaDoSegundo <= distanciaDoPrimeiro ? noSegundoCiclo : noPrimeiroCiclo;
    }

    private static int fator(String digitos) {
        return Integer.parseInt(digitos.substring(33, 37));
    }

    private static String codigoDeBarrasSemDigito(String digitos) {
        return digitos.substring(0, 4) + digitos.substring(33, 47) + digitos.substring(4, 9)
                + digitos.substring(10, 20) + digitos.substring(21, 31);
    }

    private static int digito(String digitos, int posicao) {
        return digitos.charAt(posicao) - '0';
    }

    private static int modulo10(String bloco) {
        int soma = 0;
        boolean dobra = true;
        for (int i = bloco.length() - 1; i >= 0; i--) {
            int produto = (bloco.charAt(i) - '0') * (dobra ? 2 : 1);
            soma += produto / 10 + produto % 10;
            dobra = !dobra;
        }
        return (10 - soma % 10) % 10;
    }

    private static int modulo11(String bloco) {
        int soma = 0;
        int peso = 2;
        for (int i = bloco.length() - 1; i >= 0; i--) {
            soma += (bloco.charAt(i) - '0') * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = 11 - soma % 11;
        return resto == 0 || resto == 10 || resto == 11 ? 1 : resto;
    }
}
