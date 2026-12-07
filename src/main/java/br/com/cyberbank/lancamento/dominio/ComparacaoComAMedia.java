package br.com.cyberbank.lancamento.dominio;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.GastoDeCategoria;

public final class ComparacaoComAMedia {

    public static final int MESES_NA_JANELA = 12;
    public static final int MINIMO_DE_MESES = 3;

    public record Linha(Long categoriaId, String nome, String cor, long noMesCentavos,
                        long mediaCentavos, long diferencaCentavos,
                        Integer diferencaPercentual) {
    }

    public record Resultado(YearMonth foco, int mesesNaMedia, boolean compara,
                            List<Linha> linhas) {
    }

    private ComparacaoComAMedia() {
    }

    public static YearMonth inicioDaJanela(YearMonth foco) {
        return foco.minusMonths(MESES_NA_JANELA);
    }

    public static Resultado calcular(YearMonth foco, YearMonth primeiroMesDoAmbiente,
            Map<YearMonth, List<GastoDeCategoria>> gastoPorMes) {

        List<YearMonth> janela = new ArrayList<>();
        if (primeiroMesDoAmbiente != null) {
            for (YearMonth mes = inicioDaJanela(foco); mes.isBefore(foco); mes = mes.plusMonths(1)) {
                if (!mes.isBefore(primeiroMesDoAmbiente)) {
                    janela.add(mes);
                }
            }
        }

        if (janela.size() < MINIMO_DE_MESES) {
            return new Resultado(foco, janela.size(), false, List.of());
        }

        Map<Long, Soma> porRaiz = new LinkedHashMap<>();
        for (GastoDeCategoria linha : gastoPorMes.getOrDefault(foco, List.of())) {
            porRaiz.computeIfAbsent(linha.categoriaId(), id -> new Soma(linha)).noMes +=
                    linha.totalCentavos();
        }
        for (YearMonth mes : janela) {
            for (GastoDeCategoria linha : gastoPorMes.getOrDefault(mes, List.of())) {
                porRaiz.computeIfAbsent(linha.categoriaId(), id -> new Soma(linha)).naJanela +=
                        linha.totalCentavos();
            }
        }

        List<Linha> linhas = new ArrayList<>();
        for (Soma soma : porRaiz.values()) {
            long media = Math.round((double) soma.naJanela / janela.size());
            if (soma.noMes == 0 && media == 0) {
                continue;
            }
            long diferenca = soma.noMes - media;
            Integer percentual = media == 0
                    ? null
                    : (int) Math.round(diferenca * 100.0 / Math.abs(media));
            linhas.add(new Linha(soma.categoriaId, soma.nome, soma.cor, soma.noMes, media,
                    diferenca, percentual));
        }
        linhas.sort(Comparator.comparingLong((Linha linha) -> Math.abs(linha.diferencaCentavos()))
                .reversed()
                .thenComparing(Comparator.comparingLong(Linha::noMesCentavos).reversed()));

        return new Resultado(foco, janela.size(), true, linhas);
    }

    private static final class Soma {

        private final Long categoriaId;
        private final String nome;
        private final String cor;
        private long noMes;
        private long naJanela;

        Soma(GastoDeCategoria linha) {
            this.categoriaId = linha.categoriaId();
            this.nome = linha.nome();
            this.cor = linha.cor();
        }
    }
}
