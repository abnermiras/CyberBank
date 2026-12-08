package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;

public record PagamentoLido(LocalDate data, String descricao, long valorCentavos) {
}
