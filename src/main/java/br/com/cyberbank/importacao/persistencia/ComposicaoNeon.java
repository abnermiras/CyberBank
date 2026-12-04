package br.com.cyberbank.importacao.persistencia;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.ItemImportado;
import br.com.cyberbank.importacao.dominio.LinhaDigitavel;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

final class ComposicaoNeon {

    private static final String MARCA_DA_ADMINISTRADORA = "Nº Neon";
    private static final String INICIO_DO_QUADRO = "COMPOSIÇÃO DO BOLETO";
    private static final String FIM_DO_QUADRO = "TOTAL";
    private static final String VALOR = "-?\\d{1,3}(?:\\.\\d{3})*,\\d{2}";

    private static final Pattern SO_UM_VALOR = Pattern.compile("^" + VALOR + "$");
    private static final Pattern CABECALHO = Pattern.compile(
            "^(\\d{2}) (\\d{4}) (" + VALOR + ") \\d{2}/\\d{2}/\\d{2}\\s*Nosso Numero (\\S+)$",
            Pattern.MULTILINE);
    private static final Pattern VALOR_DO_DOCUMENTO = Pattern.compile(
            "(" + VALOR + ")\\s*\\(=\\) Valor do Documento");
    private static final Pattern LINHA_DIGITAVEL = Pattern.compile(
            "(\\d{5}\\.\\d{5})\\s+(\\d{5}\\.\\d{6})\\s+(\\d{5}\\.\\d{6})\\s+(\\d)\\s+(\\d{14})");
    private static final Pattern NOSSO_NUMERO = Pattern.compile("Nosso Numero\\s+(\\S+)");

    private ComposicaoNeon() {
    }

    static DocumentoLido ler(List<String> linhasDoPdf, LocalDate referencia) {
        List<String> linhas = linhasDoPdf.stream().map(String::strip).toList();
        String texto = String.join("\n", linhas);

        if (linhas.stream().noneMatch(linha -> linha.contains(MARCA_DA_ADMINISTRADORA))) {
            throw outroTipo();
        }

        Matcher linhaDigitavel = LINHA_DIGITAVEL.matcher(texto);
        if (!linhaDigitavel.find()) {
            throw outroTipo();
        }
        LinhaDigitavel linha = LinhaDigitavel.de(linhaDigitavel.group());

        Matcher cabecalho = CABECALHO.matcher(texto);
        int inicio = linhas.indexOf(INICIO_DO_QUADRO);
        if (!cabecalho.find() || inicio < 0) {
            throw outroTipo();
        }

        List<String> descricoes = new ArrayList<>();
        int posicao = inicio + 1;
        while (posicao < linhas.size() && !ehValor(linhas.get(posicao))
                && !linhas.get(posicao).equals(FIM_DO_QUADRO)) {
            if (!linhas.get(posicao).isEmpty()) {
                descricoes.add(linhas.get(posicao).replaceAll("\\s+", " "));
            }
            posicao++;
        }

        List<Long> valores = new ArrayList<>();
        while (posicao < linhas.size() && ehValor(linhas.get(posicao))) {
            valores.add(centavos(linhas.get(posicao)));
            posicao++;
        }

        int quantidade = descricoes.size();
        boolean fechouOQuadro = posicao < linhas.size()
                && linhas.get(posicao).equals(FIM_DO_QUADRO);
        boolean umaCopia = valores.size() == quantidade + 1;
        boolean duasCopiasIguais = valores.size() == 2 * (quantidade + 1)
                && valores.subList(0, quantidade + 1)
                        .equals(valores.subList(quantidade + 1, valores.size()));

        if (quantidade == 0 || !fechouOQuadro || !(umaCopia || duasCopiasIguais)) {
            throw new RegraDeDominioException(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
        }

        List<ItemImportado> itens = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            itens.add(new ItemImportado(i + 1, descricoes.get(i), valores.get(i)));
        }

        List<Long> totaisImpressos = new ArrayList<>();
        totaisImpressos.add(valores.get(quantidade));
        totaisImpressos.add(centavos(cabecalho.group(3)));
        Matcher valorDoDocumento = VALOR_DO_DOCUMENTO.matcher(texto);
        if (valorDoDocumento.find()) {
            totaisImpressos.add(centavos(valorDoDocumento.group(1)));
        }

        return DocumentoLido.conferido(TipoDeDocumento.BOLETO_CONDOMINIO_NEON, linha,
                cabecalho.group(4), cabecalho.group(1) + "/" + cabecalho.group(2),
                linha.vencimento(referencia), itens, totaisImpressos);
    }

    static Optional<String> nossoNumeroEm(List<String> linhasDoPdf) {
        Matcher nossoNumero = NOSSO_NUMERO.matcher(String.join("\n", linhasDoPdf));
        return nossoNumero.find() ? Optional.of(nossoNumero.group(1)) : Optional.empty();
    }

    private static boolean ehValor(String linha) {
        return SO_UM_VALOR.matcher(linha).matches();
    }

    private static long centavos(String valor) {
        return Long.parseLong(valor.replace(".", "").replace(",", ""));
    }

    private static RegraDeDominioException outroTipo() {
        return new RegraDeDominioException(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }
}
