package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;

public record TransacaoOfx(LocalDate data, long valorCentavos, String descricao, boolean debito) {
}
