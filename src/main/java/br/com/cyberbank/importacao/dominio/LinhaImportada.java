package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;

public record LinhaImportada(int posicao, TipoDeLinhaImportada tipo, String chave, String codigo,
                             LocalDate data, String descricao, long valorCentavos,
                             MeioDoExtrato meio, ParcelaLida parcela, String compra,
                             boolean ignorada) {

    static LinhaImportada de(ItemImportado item) {
        return new LinhaImportada(item.linha(), TipoDeLinhaImportada.ITEM, null, null, null,
                item.descricao(), item.valorCentavos(), null, null, null, false);
    }

    static LinhaImportada de(LinhaDeHolerite item) {
        return new LinhaImportada(item.linha(), TipoDeLinhaImportada.ITEM, null, item.codigo(),
                null, item.descricao(), item.valorCentavos(), null, null, null, false);
    }

    static LinhaImportada de(int posicao, LinhaDeFaturaOfx item) {
        return new LinhaImportada(posicao, TipoDeLinhaImportada.ITEM, item.chave(), null,
                item.data(), item.descricao(), item.valorCentavos(), null, item.parcela(),
                item.compra(), false);
    }

    static LinhaImportada de(int posicao, PagamentoLido pagamento) {
        return new LinhaImportada(posicao, TipoDeLinhaImportada.PAGAMENTO, null, null,
                pagamento.data(), pagamento.descricao(), pagamento.valorCentavos(), null, null,
                null, false);
    }

    static LinhaImportada de(int posicao, LinhaDeExtrato linha) {
        return new LinhaImportada(posicao, TipoDeLinhaImportada.de(linha.tipo()), linha.chave(),
                null, linha.data(), linha.descricao(), linha.valorCentavos(), linha.meio(), null,
                null, false);
    }

    LinhaImportada comIgnorada(boolean nova) {
        return new LinhaImportada(posicao, tipo, chave, codigo, data, descricao, valorCentavos,
                meio, parcela, compra, nova);
    }
}
