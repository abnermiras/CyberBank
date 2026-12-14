package br.com.cyberbank.importacao.dominio;

public record ItemImportado(int linha, String descricao, long valorCentavos) {

    public String grupo() {
        String antesDoPrimeiroNumero = descricao.split("[\\d(]", 2)[0].strip();
        return antesDoPrimeiroNumero.isEmpty() ? descricao : antesDoPrimeiroNumero;
    }

    public boolean credito() {
        return valorCentavos < 0;
    }

    public long valorSemSinal() {
        return Math.abs(valorCentavos);
    }
}
