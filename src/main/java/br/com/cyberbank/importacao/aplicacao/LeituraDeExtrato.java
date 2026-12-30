package br.com.cyberbank.importacao.aplicacao;

import java.util.List;

import br.com.cyberbank.importacao.dominio.ExtratoDeContaLido;

public record LeituraDeExtrato(Long documentoId, Long contaId, ExtratoDeContaLido lido,
                               AberturaPeloExtrato.Proposta abertura,
                               long saldoDoSistemaAntesCentavos, long saldoDoSistemaCentavos,
                               List<LinhaDoExtratoLida> linhas,
                               List<LinhaResolvida> resolvidas) {
}
