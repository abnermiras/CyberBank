package br.com.cyberbank.importacao.dominio;

public interface OfxGateway {

    ExtratoOfx ler(byte[] arquivo);
}
