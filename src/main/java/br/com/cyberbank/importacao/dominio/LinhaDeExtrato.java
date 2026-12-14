package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;

public record LinhaDeExtrato(String chave, LocalDate data, String descricao, long valorCentavos,
                             TipoDeLinhaDeExtrato tipo, MeioDoExtrato meio) {
}
