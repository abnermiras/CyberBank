package br.com.cyberbank.importacao.dominio;

public record OrigemDeImportacao(
        Long ambienteId,
        TipoDeDocumento fonte,
        String documento,
        int linha,
        Long lancamentoId,
        boolean casada) {

    public OrigemDeImportacao(Long ambienteId, TipoDeDocumento fonte, String documento, int linha,
            Long lancamentoId) {
        this(ambienteId, fonte, documento, linha, lancamentoId, false);
    }
}
