package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtratoRepository;

import org.springframework.stereotype.Repository;

@Repository
public class RascunhoDeExtratoRepositoryJpa implements RascunhoDeExtratoRepository {

    private final RascunhoDeExtratoJpa jpa;

    RascunhoDeExtratoRepositoryJpa(RascunhoDeExtratoJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Map<String, RascunhoDeExtrato> buscar(Long ambienteId, Collection<String> chaves) {
        return chaves.isEmpty()
                ? Map.of()
                : jpa.findByAmbienteIdAndChaveIn(ambienteId, chaves).stream()
                        .map(RascunhoDeExtratoEntity::paraDominio)
                        .collect(Collectors.toUnmodifiableMap(RascunhoDeExtrato::chave,
                                Function.identity()));
    }

    @Override
    public void salvar(Long ambienteId, Long contaId, RascunhoDeExtrato rascunho,
            Instant agora) {
        RascunhoDeExtratoEntity entidade = jpa
                .findByAmbienteIdAndChave(ambienteId, rascunho.chave())
                .orElseGet(() -> new RascunhoDeExtratoEntity(ambienteId, rascunho.chave()));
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
