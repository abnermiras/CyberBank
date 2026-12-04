package br.com.cyberbank.importacao.dominio;

public interface DocumentoGateway {

    DocumentoLido ler(TipoDeDocumento tipo, byte[] arquivo);
}
