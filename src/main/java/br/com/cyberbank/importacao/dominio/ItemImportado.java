package br.com.cyberbank.importacao.dominio;

public record ItemImportado(int linha, String descricao, long valorCentavos) {

    public boolean credito() {
        return valorCentavos < 0;
    }

    public long valorSemSinal() {
        return Math.abs(valorCentavos);
    }
}
