package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record CasamentoPossivel(TipoDeCasamento tipo, List<Long> lancamentoIds, LocalDate data,
                                long valorCentavos, long lancadoCentavos, String descricao) {

    public static final int MAIOR_TOLERANCIA = 10;

    private record Par(int ordem, LinhaDeExtrato linha, CasamentoPossivel casamento) {
    }

    public CasamentoPossivel {
        lancamentoIds = List.copyOf(lancamentoIds);
    }

    public boolean serveA(LinhaDeExtrato linha) {
        if (distanciaDe(linha) > tipo.diasDeTolerancia()) {
            return false;
        }
        if (tipo == TipoDeCasamento.PAGAMENTO_DE_FATURA
                && linha.tipo() == TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA) {
            return Long.signum(valorCentavos) == Long.signum(linha.valorCentavos());
        }
        return valorCentavos == linha.valorCentavos();
    }

    public boolean temExatamente(Collection<Long> ids) {
        return ids.size() == lancamentoIds.size()
                && Set.copyOf(lancamentoIds).equals(new HashSet<>(ids));
    }

    public static Map<String, CasamentoPossivel> distribuir(List<LinhaDeExtrato> linhas,
            List<CasamentoPossivel> possiveis) {

        List<Par> pares = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            for (CasamentoPossivel possivel : possiveis) {
                if (possivel.serveA(linhas.get(i))) {
                    pares.add(new Par(i, linhas.get(i), possivel));
                }
            }
        }
        pares.sort(Comparator.comparing((Par par) -> par.casamento().tipo())
                .thenComparingLong(par -> Math.abs(
                        par.casamento().valorCentavos() - par.linha().valorCentavos()))
                .thenComparingLong(par -> par.casamento().distanciaDe(par.linha()))
                .thenComparingInt(Par::ordem)
                .thenComparing(par -> par.casamento().lancamentoIds().getFirst()));

        Map<String, CasamentoPossivel> escolhidos = new HashMap<>();
        Set<Long> usados = new HashSet<>();
        for (Par par : pares) {
            if (escolhidos.containsKey(par.linha().chave())
                    || par.casamento().lancamentoIds().stream().anyMatch(usados::contains)) {
                continue;
            }
            escolhidos.put(par.linha().chave(), par.casamento());
            usados.addAll(par.casamento().lancamentoIds());
        }
        return Map.copyOf(escolhidos);
    }

    private long distanciaDe(LinhaDeExtrato linha) {
        return Math.abs(ChronoUnit.DAYS.between(data, linha.data()));
    }
}
