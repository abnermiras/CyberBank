package br.com.cyberbank.importacao.api;

import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.importacao.aplicacao.DestinoDaLinha;
import br.com.cyberbank.importacao.aplicacao.LinhaResolvida;
import br.com.cyberbank.lancamento.dominio.Sentido;

public record LinhaResolvidaResponse(int linha, String chave, LocalDate data, String descricao,
                                     long valor, DestinoDaLinha destino,
                                     List<LancamentoResponse> lancamentos) {

    public record LancamentoResponse(Long id, String descricao, Long categoriaId,
            String categoria, Sentido sentido, long valor) {
    }

    static List<LinhaResolvidaResponse> de(List<LinhaResolvida> resolvidas) {
        return resolvidas.stream()
                .map(resolvida -> new LinhaResolvidaResponse(resolvida.linha().posicao(),
                        resolvida.linha().chave(), resolvida.linha().data(),
                        resolvida.linha().descricao(), resolvida.linha().valorCentavos(),
                        resolvida.destino(),
                        resolvida.lancamentos().stream()
                                .map(feito -> new LancamentoResponse(feito.id(),
                                        feito.descricao(), feito.categoriaId(),
                                        feito.categoria(), feito.sentido(),
                                        feito.valorCentavos()))
                                .toList()))
                .toList();
    }
}
