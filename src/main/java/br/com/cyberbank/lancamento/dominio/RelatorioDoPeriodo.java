package br.com.cyberbank.lancamento.dominio;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.Bucket;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.CategoriaDoRelatorio;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.GastoDeCategoria;

public final class RelatorioDoPeriodo {

    public record BucketNoMes(YearMonth mes, Bucket bucket) {
    }

    public record BucketLido(Long faturaId, YearMonth mesDoEfeito, Bucket bucket) {
    }

    public record Mes(YearMonth mes, long entrouCentavos, long saiuCentavos) {
    }

    public record LinhaDeCategoria(Long categoriaId, String nome, String cor,
                                   long totalCentavos, long lancamentos, List<Long> porMes,
                                   List<LinhaDeCategoria> filhas) {
    }

    private RelatorioDoPeriodo() {
    }

    public static List<BucketNoMes> naCompetencia(List<BucketLido> lidos,
            Map<Long, YearMonth> competenciasDasFaturas) {
        return lidos.stream()
                .map(lido -> new BucketNoMes(
                        CompetenciaDoGasto.de(
                                lido.faturaId() == null ? null
                                        : competenciasDasFaturas.get(lido.faturaId()),
                                lido.mesDoEfeito()),
                        lido.bucket()))
                .toList();
    }

    public static Map<YearMonth, List<Bucket>> agruparPorMes(List<BucketNoMes> buckets) {
        Map<YearMonth, List<Bucket>> porMes = new HashMap<>();
        for (BucketNoMes noMes : buckets) {
            porMes.computeIfAbsent(noMes.mes(), mes -> new ArrayList<>()).add(noMes.bucket());
        }
        return porMes;
    }

    public static List<Mes> serie(List<YearMonth> meses, List<BucketNoMes> buckets,
            Map<Long, CategoriaDoRelatorio> categorias) {
        Map<YearMonth, List<Bucket>> porMes = agruparPorMes(buckets);
        return meses.stream().map(mes -> {
            List<Bucket> doMes = porMes.getOrDefault(mes, List.of());
            return new Mes(mes,
                    RelatorioDoMes.somarSentido(doMes, categorias, Sentido.ENTRADA),
                    RelatorioDoMes.somarSentido(doMes, categorias, Sentido.SAIDA));
        }).toList();
    }

    public static Map<YearMonth, List<GastoDeCategoria>> gastoPorMes(List<BucketNoMes> buckets,
            Map<Long, CategoriaDoRelatorio> categorias) {
        Map<YearMonth, List<GastoDeCategoria>> gasto = new HashMap<>();
        agruparPorMes(buckets).forEach((mes, doMes) ->
                gasto.put(mes, RelatorioDoMes.gastoPorCategoria(doMes, categorias)));
        return gasto;
    }

    public static List<LinhaDeCategoria> categorias(List<YearMonth> meses,
            List<BucketNoMes> buckets, Map<Long, CategoriaDoRelatorio> categorias) {

        Map<YearMonth, Integer> posicao = new HashMap<>();
        for (int i = 0; i < meses.size(); i++) {
            posicao.put(meses.get(i), i);
        }

        Map<Long, Acumulado> porRaiz = new LinkedHashMap<>();
        Map<Long, Map<Long, Acumulado>> porFolha = new HashMap<>();

        for (BucketNoMes noMes : buckets) {
            Integer indice = posicao.get(noMes.mes());
            Bucket bucket = noMes.bucket();
            CategoriaDoRelatorio categoria = RelatorioDoMes.buscar(categorias, bucket.categoriaId());
            if (indice == null || !RelatorioDoMes.contaComoGasto(bucket, categoria)) {
                continue;
            }
            CategoriaDoRelatorio raiz = RelatorioDoMes.raizDe(categoria, categorias);
            Long chaveDaRaiz = raiz == null ? null : raiz.id();
            long valor = RelatorioDoMes.comSinal(bucket);

            porRaiz.computeIfAbsent(chaveDaRaiz, chave -> new Acumulado(raiz, meses.size()))
                    .somar(indice, valor, bucket.lancamentos());

            if (categoria != null) {
                porFolha.computeIfAbsent(chaveDaRaiz, chave -> new LinkedHashMap<>())
                        .computeIfAbsent(categoria.id(), chave -> new Acumulado(categoria, meses.size()))
                        .somar(indice, valor, bucket.lancamentos());
            }
        }

        List<LinhaDeCategoria> linhas = new ArrayList<>();
        porRaiz.forEach((chaveDaRaiz, raiz) -> {
            if (raiz.semMovimento()) {
                return;
            }
            linhas.add(raiz.paraLinha(filhas(chaveDaRaiz, porFolha.get(chaveDaRaiz))));
        });
        linhas.sort(PELO_TOTAL);
        return linhas;
    }

    private static List<LinhaDeCategoria> filhas(Long chaveDaRaiz, Map<Long, Acumulado> folhas) {
        if (folhas == null) {
            return List.of();
        }
        boolean temFilhaDeVerdade = folhas.keySet().stream()
                .anyMatch(id -> !Objects.equals(id, chaveDaRaiz));
        if (!temFilhaDeVerdade) {
            return List.of();
        }
        List<LinhaDeCategoria> filhas = new ArrayList<>();
        folhas.values().forEach(folha -> {
            if (!folha.semMovimento()) {
                filhas.add(folha.paraLinha(List.of()));
            }
        });
        filhas.sort(PELO_TOTAL);
        return filhas;
    }

    private static final Comparator<LinhaDeCategoria> PELO_TOTAL =
            Comparator.comparingLong(LinhaDeCategoria::totalCentavos).reversed();

    private static final class Acumulado {

        private final CategoriaDoRelatorio categoria;
        private final long[] porMes;
        private long total;
        private long lancamentos;

        Acumulado(CategoriaDoRelatorio categoria, int meses) {
            this.categoria = categoria;
            this.porMes = new long[meses];
        }

        void somar(int indice, long valor, long quantidade) {
            porMes[indice] += valor;
            total += valor;
            lancamentos += quantidade;
        }

        boolean semMovimento() {
            return Arrays.stream(porMes).allMatch(valor -> valor == 0);
        }

        LinhaDeCategoria paraLinha(List<LinhaDeCategoria> filhas) {
            return new LinhaDeCategoria(
                    categoria == null ? null : categoria.id(),
                    categoria == null ? null : categoria.nome(),
                    categoria == null ? null : categoria.cor(),
                    total, lancamentos, Arrays.stream(porMes).boxed().toList(), filhas);
        }
    }
}
