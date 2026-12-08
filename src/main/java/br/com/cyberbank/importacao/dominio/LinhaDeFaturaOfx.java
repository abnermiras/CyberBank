package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;

public record LinhaDeFaturaOfx(String chave, LocalDate data, String descricao, long valorCentavos,
                               ParcelaLida parcela, String compra) {

    public boolean ehParcela() {
        return parcela != null;
    }
}
