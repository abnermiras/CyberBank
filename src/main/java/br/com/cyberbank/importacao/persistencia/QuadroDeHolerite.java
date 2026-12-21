package br.com.cyberbank.importacao.persistencia;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.LinhaDeHolerite;

final class QuadroDeHolerite {

    private static final String TITULO = "Demonstrativo de Pagamento";
    private static final String BLOCO_IGNORADO = "BASE / OUTROS";
    private static final String VALOR = "\\d{1,3}(?:\\.\\d{3})*,\\d{2}";

    private static final Pattern CABECALHO_DO_QUADRO =
            Pattern.compile("^CONTA\\s+QTDE\\s+VENCIMENTOS\\s+DESCONTOS$");
    private static final Pattern CABECALHO_DOS_TOTAIS =
            Pattern.compile("^VENCIMENTOS\\s+DESCONTOS\\s+LÍQUIDO$");
    private static final Pattern MARCA_DOS_TOTAIS = Pattern.compile("^TOTAIS(\\s.*)?$");
    private static final Pattern TOTAIS = Pattern.compile(
            "^TOTAIS\\s+(" + VALOR + ")\\s+(" + VALOR + ")\\s+(" + VALOR + ")$");
    private static final Pattern ITEM =
            Pattern.compile("^(\\d{4})\\s+(.+?)\\s+(" + VALOR + ")$");
    private static final Pattern QUANTIDADE_NO_FIM = Pattern.compile("\\s+\\d+(?:\\.\\d+)?$");
    private static final Pattern REFERENCIA =
            Pattern.compile("^\\d{2}/(\\p{L}+)/(\\d{4})(?:\\s.*)?$");
    private static final Pattern PAGAMENTO =
            Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})(?:\\s.*)?$");

    private static final Map<String, Integer> MESES = Map.ofEntries(
            Map.entry("janeiro", 1), Map.entry("fevereiro", 2), Map.entry("março", 3),
            Map.entry("abril", 4), Map.entry("maio", 5), Map.entry("junho", 6),
            Map.entry("julho", 7), Map.entry("agosto", 8), Map.entry("setembro", 9),
            Map.entry("outubro", 10), Map.entry("novembro", 11), Map.entry("dezembro", 12));

    private QuadroDeHolerite() {
    }

    static HoleriteLido ler(List<String> linhasDoPdf) {
        List<String> linhas = linhasDoPdf.stream().map(String::strip).toList();

        int inicio = indiceDe(linhas, CABECALHO_DO_QUADRO, 0);
        if (!linhas.contains(TITULO) || inicio < 0 || indiceDe(linhas, MARCA_DOS_TOTAIS, inicio) < 0) {
            throw outroTipo();
        }

        List<String> cabecalho = linhas.subList(0, inicio);
        YearMonth referencia = referenciaEm(cabecalho).orElseThrow(QuadroDeHolerite::outroTipo);
        LocalDate dataPagamento = pagamentoEm(cabecalho).orElseThrow(QuadroDeHolerite::outroTipo);

        int fim = fimDoQuadro(linhas, inicio + 1);
        List<LinhaDeHolerite> itens = new ArrayList<>();
        for (String linha : linhas.subList(inicio + 1, fim)) {
            if (linha.isEmpty()) {
                continue;
            }
            Matcher item = ITEM.matcher(linha);
            if (!item.matches()) {
                throw naoConfere();
            }
            itens.add(new LinhaDeHolerite(itens.size() + 1, item.group(1),
                    descricao(item.group(2)), centavos(item.group(3))));
        }

        Matcher totais = linhas.subList(fim, linhas.size()).stream()
                .map(TOTAIS::matcher)
                .filter(Matcher::matches)
                .findFirst()
                .orElseThrow(QuadroDeHolerite::naoConfere);

        return HoleriteLido.conferido(dataPagamento, referencia,
                centavos(totais.group(1)), centavos(totais.group(2)), centavos(totais.group(3)),
                itens);
    }

    static Optional<String> rotuloEm(List<String> linhasDoPdf) {
        List<String> linhas = linhasDoPdf.stream().map(String::strip).toList();
        Optional<YearMonth> referencia = referenciaEm(linhas);
        Optional<LocalDate> pagamento = pagamentoEm(linhas);
        if (referencia.isEmpty() || pagamento.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(String.format("%02d/%d pago em %02d/%02d/%d",
                referencia.get().getMonthValue(), referencia.get().getYear(),
                pagamento.get().getDayOfMonth(), pagamento.get().getMonthValue(),
                pagamento.get().getYear()));
    }

    private static int fimDoQuadro(List<String> linhas, int depoisDoCabecalho) {
        for (int i = depoisDoCabecalho; i < linhas.size(); i++) {
            String linha = linhas.get(i);
            if (linha.contains(BLOCO_IGNORADO)
                    || CABECALHO_DOS_TOTAIS.matcher(linha).matches()
                    || MARCA_DOS_TOTAIS.matcher(linha).matches()) {
                return i;
            }
        }
        throw naoConfere();
    }

    private static Optional<YearMonth> referenciaEm(List<String> linhas) {
        for (String linha : linhas) {
            Matcher referencia = REFERENCIA.matcher(linha);
            if (referencia.matches()) {
                Integer mes = MESES.get(referencia.group(1).toLowerCase(Locale.ROOT));
                if (mes != null) {
                    return Optional.of(YearMonth.of(Integer.parseInt(referencia.group(2)), mes));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<LocalDate> pagamentoEm(List<String> linhas) {
        for (String linha : linhas) {
            Matcher pagamento = PAGAMENTO.matcher(linha);
            if (pagamento.matches()) {
                try {
                    return Optional.of(LocalDate.of(Integer.parseInt(pagamento.group(3)),
                            Integer.parseInt(pagamento.group(2)),
                            Integer.parseInt(pagamento.group(1))));
                } catch (DateTimeException dataImpossivel) {
                    return Optional.empty();
                }
            }
        }
        return Optional.empty();
    }

    private static int indiceDe(List<String> linhas, Pattern padrao, int aPartirDe) {
        for (int i = aPartirDe; i < linhas.size(); i++) {
            if (padrao.matcher(linhas.get(i)).matches()) {
                return i;
            }
        }
        return -1;
    }

    private static String descricao(String texto) {
        return QUANTIDADE_NO_FIM.matcher(texto.replaceAll("\\s+", " ")).replaceFirst("");
    }

    private static long centavos(String valor) {
        return Long.parseLong(valor.replace(".", "").replace(",", ""));
    }

    private static RegraDeDominioException outroTipo() {
        return new RegraDeDominioException(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }

    private static RegraDeDominioException naoConfere() {
        return new RegraDeDominioException(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
    }
}
