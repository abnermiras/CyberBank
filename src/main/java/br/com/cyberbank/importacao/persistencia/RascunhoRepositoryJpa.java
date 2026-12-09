package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.RascunhoRepository;

import org.springframework.stereotype.Repository;

@Repository
public class RascunhoRepositoryJpa implements RascunhoRepository {

    private final RascunhoDeFaturaOfxJpa jpa;

    RascunhoRepositoryJpa(RascunhoDeFaturaOfxJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Map<String, RascunhoDeFaturaOfx> buscar(Long ambienteId, Collection<String> chaves) {
        return chaves.isEmpty()
                ? Map.of()
                : jpa.findByAmbienteIdAndChaveIn(ambienteId, chaves).stream()
                        .map(RascunhoDeFaturaOfxEntity::paraDominio)
                        .collect(Collectors.toUnmodifiableMap(RascunhoDeFaturaOfx::chave,
                                Function.identity()));
    }

    @Override
    public void salvar(Long ambienteId, Long contaId, RascunhoDeFaturaOfx rascunho,
            Instant agora) {
        RascunhoDeFaturaOfxEntity entidade = jpa
                .findByAmbienteIdAndChave(ambienteId, rascunho.chave())
                .orElseGet(() -> new RascunhoDeFaturaOfxEntity(ambienteId, rascunho.chave()));
        entidade.copiar(contaId, rascunho, agora);
        jpa.save(entidade);
    }

    @Override
    public void apagar(Long ambienteId, Collection<String> chaves) {
        if (!chaves.isEmpty()) {
            jpa.apagar(ambienteId, chaves);
        }
    }
}
