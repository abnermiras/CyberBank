package br.com.cyberbank.importacao.dominio;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;

public interface RascunhoDeExtratoRepository {

    Map<String, RascunhoDeExtrato> buscar(Long ambienteId, Collection<String> chaves);

    void salvar(Long ambienteId, Long contaId, RascunhoDeExtrato rascunho, Instant agora);

    void apagar(Long ambienteId, Collection<String> chaves);
}
