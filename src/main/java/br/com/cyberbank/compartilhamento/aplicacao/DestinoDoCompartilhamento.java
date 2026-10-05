package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Instant;

public record DestinoDoCompartilhamento(Long ambienteDestinoId, String ambienteDestinoNome,
        String recebidoPor, Instant criadoEm) {
}
