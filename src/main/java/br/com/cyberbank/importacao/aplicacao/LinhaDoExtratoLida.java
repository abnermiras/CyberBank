package br.com.cyberbank.importacao.aplicacao;

import br.com.cyberbank.importacao.dominio.CasamentoPossivel;
import br.com.cyberbank.importacao.dominio.EstadoDaLinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.LinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;

public record LinhaDoExtratoLida(LinhaDeExtrato linha, EstadoDaLinhaDeExtrato estado,
                                 CasamentoPossivel casamento, Long meioId,
                                 RascunhoDeExtrato rascunho) {
}
