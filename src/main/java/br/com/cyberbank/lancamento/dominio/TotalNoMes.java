package br.com.cyberbank.lancamento.dominio;

import java.time.YearMonth;

public record TotalNoMes(YearMonth mes, long totalCentavos) {
}
