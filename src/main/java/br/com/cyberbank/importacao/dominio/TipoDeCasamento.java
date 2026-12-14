package br.com.cyberbank.importacao.dominio;

public enum TipoDeCasamento {

    PAGAMENTO_DE_FATURA(10),
    HOLERITE(3),
    BOLETO(10),
    LANCAMENTO(3);

    private final int diasDeTolerancia;

    TipoDeCasamento(int diasDeTolerancia) {
        this.diasDeTolerancia = diasDeTolerancia;
    }

    public int diasDeTolerancia() {
        return diasDeTolerancia;
    }
}
