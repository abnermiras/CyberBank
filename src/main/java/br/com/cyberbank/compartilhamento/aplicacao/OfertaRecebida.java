package br.com.cyberbank.compartilhamento.aplicacao;

import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;

public record OfertaRecebida(OfertaDeCartao oferta, String ambienteOrigemNome,
        String oferecidaPorNome) {
}
