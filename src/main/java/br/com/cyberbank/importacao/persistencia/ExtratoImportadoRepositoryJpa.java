package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.EstadoDaLinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.ExtratoImportadoRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
public class ExtratoImportadoRepositoryJpa implements ExtratoImportadoRepository {

    private final LinhaDeExtratoJpa linhas;
    private final LinhaDeExtratoLancamentoJpa vinculos;

    ExtratoImportadoRepositoryJpa(LinhaDeExtratoJpa linhas, LinhaDeExtratoLancamentoJpa vinculos) {
        this.linhas = linhas;
        this.vinculos = vinculos;
    }

    @Override
    public Map<String, EstadoDaLinhaDeExtrato> estados(Long ambienteId,
            Collection<String> chaves) {
        if (chaves.isEmpty()) {
            return Map.of();
        }
        Map<String, EstadoDaLinhaDeExtrato> estados = new HashMap<>();
        linhas.comLancamento(ambienteId, chaves)
                .forEach(chave -> estados.put(chave, EstadoDaLinhaDeExtrato.JA_IMPORTADA));
        linhas.ignoradas(ambienteId, chaves)
                .forEach(chave -> estados.put(chave, EstadoDaLinhaDeExtrato.IGNORADA));
        return Map.copyOf(estados);
    }

    @Override
    public Set<Long> lancamentosVinculados(Long ambienteId, Collection<Long> lancamentoIds) {
        return lancamentoIds.isEmpty()
                ? Set.of()
                : Set.copyOf(vinculos.vinculados(ambienteId, lancamentoIds));
    }

    @Override
    public void gravar(Long ambienteId, Long contaId, String chave, List<Long> lancamentoIds) {
        Long linhaId = criar(ambienteId, contaId, chave, false);
        try {
            vinculos.saveAllAndFlush(lancamentoIds.stream()
                    .map(id -> new LinhaDeExtratoLancamentoEntity(ambienteId, linhaId, id))
                    .toList());
        } catch (DataIntegrityViolationException lancamentoJaVinculado) {
            throw new RegraDeDominioException(CodigoDeErro.CASAMENTO_INVALIDO);
        }
    }

    @Override
    public void gravarIgnorada(Long ambienteId, Long contaId, String chave) {
        criar(ambienteId, contaId, chave, true);
    }

    private Long criar(Long ambienteId, Long contaId, String chave, boolean ignorada) {
        linhas.apagarSemLancamento(ambienteId, chave);
        try {
            return linhas.saveAndFlush(
                    new LinhaDeExtratoEntity(ambienteId, contaId, chave, ignorada)).id();
        } catch (DataIntegrityViolationException linhaRepetida) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }
}
