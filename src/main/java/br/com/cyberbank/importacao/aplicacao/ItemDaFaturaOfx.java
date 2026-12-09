package br.com.cyberbank.importacao.aplicacao;

import br.com.cyberbank.importacao.dominio.EstadoDoItemOfx;
import br.com.cyberbank.importacao.dominio.LinhaDeFaturaOfx;

public record ItemDaFaturaOfx(LinhaDeFaturaOfx linha, EstadoDoItemOfx estado, Long lancamentoId,
                              Long parcelamentoId, Long categoriaDoParcelamento) {

    public ItemDaFaturaOfx(LinhaDeFaturaOfx linha, EstadoDoItemOfx estado, Long lancamentoId,
            Long parcelamentoId) {
        this(linha, estado, lancamentoId, parcelamentoId, null);
    }
}
