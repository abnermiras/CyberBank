package br.com.cyberbank.importacao.aplicacao;

import br.com.cyberbank.importacao.dominio.DocumentoImportado;

public record DocumentoNaLista(DocumentoImportado documento, int linhas, int resolvidas) {

    public int pendentes() {
        return linhas - resolvidas;
    }
}
