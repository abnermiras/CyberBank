package br.com.cyberbank.importacao.dominio;

public enum TipoDeLinhaImportada {
    ITEM,
    PAGAMENTO,
    PAGAMENTO_DE_FATURA,
    RENDIMENTO;

    public boolean seResolve() {
        return this != PAGAMENTO;
    }

    static TipoDeLinhaImportada de(TipoDeLinhaDeExtrato tipo) {
        return switch (tipo) {
            case COMUM -> ITEM;
            case PAGAMENTO_DE_FATURA -> PAGAMENTO_DE_FATURA;
            case RENDIMENTO -> RENDIMENTO;
        };
    }

    TipoDeLinhaDeExtrato noExtrato() {
        return switch (this) {
            case ITEM, PAGAMENTO -> TipoDeLinhaDeExtrato.COMUM;
            case PAGAMENTO_DE_FATURA -> TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA;
            case RENDIMENTO -> TipoDeLinhaDeExtrato.RENDIMENTO;
        };
    }
}
