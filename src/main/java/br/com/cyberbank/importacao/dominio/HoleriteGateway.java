package br.com.cyberbank.importacao.dominio;

public interface HoleriteGateway {

    HoleriteLido ler(byte[] arquivo);
}
