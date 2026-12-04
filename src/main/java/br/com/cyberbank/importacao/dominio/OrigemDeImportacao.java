package br.com.cyberbank.importacao.dominio;

public record OrigemDeImportacao(
        Long ambienteId,
        TipoDeDocumento fonte,
        String documento,
        int linha,
        Long lancamentoId) {
}
