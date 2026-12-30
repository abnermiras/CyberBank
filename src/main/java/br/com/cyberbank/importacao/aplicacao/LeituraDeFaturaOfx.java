package br.com.cyberbank.importacao.aplicacao;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.importacao.dominio.FaturaOfxLida;
import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx;

public record LeituraDeFaturaOfx(Long documentoId, Long contaId, FaturaOfxLida lida, YearMonth faturaSugerida,
                                 List<FaturaParaImportar> faturas, List<ItemDaFaturaOfx> itens,
                                 Map<String, RascunhoDeFaturaOfx> rascunhos,
                                 List<LinhaResolvida> resolvidas) {

    public RascunhoDeFaturaOfx rascunhoDe(String chave) {
        return rascunhos.getOrDefault(chave, RascunhoDeFaturaOfx.vazio(chave));
    }
}
