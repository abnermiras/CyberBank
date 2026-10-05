package br.com.cyberbank.compartilhamento.aplicacao;

import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.meio.dominio.Meio;

final class RotuloDoCartao {

    private RotuloDoCartao() {
    }

    static String de(Conta contrato, Meio cartao) {
        return contrato.nome() + " · " + cartao.nome();
    }
}
