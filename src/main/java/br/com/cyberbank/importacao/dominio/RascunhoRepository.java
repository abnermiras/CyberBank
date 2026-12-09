package br.com.cyberbank.importacao.dominio;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;

public interface RascunhoRepository {

    Map<String, RascunhoDeFaturaOfx> buscar(Long ambienteId, Collection<String> chaves);

    void salvar(Long ambienteId, Long contaId, RascunhoDeFaturaOfx rascunho, Instant agora);

    void apagar(Long ambienteId, Collection<String> chaves);
}
