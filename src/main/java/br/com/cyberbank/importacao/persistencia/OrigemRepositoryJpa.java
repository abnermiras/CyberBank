package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.OrigemDeImportacao;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
public class OrigemRepositoryJpa implements OrigemRepository {

    private final OrigemDeImportacaoJpa jpa;

    OrigemRepositoryJpa(OrigemDeImportacaoJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Set<Integer> linhasLancadas(Long ambienteId, TipoDeDocumento fonte, String documento) {
        return jpa.linhas(ambienteId, fonte, documento).stream()
                .map(Short::intValue)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public List<OrigemDeImportacao> lancadas(Long ambienteId, TipoDeDocumento fonte,
            Collection<String> documentos) {
        return documentos.isEmpty() ? List.of() : jpa.lancadas(ambienteId, fonte, documentos);
    }

    @Override
    public void gravar(OrigemDeImportacao origem) {
        try {
            jpa.saveAndFlush(new OrigemDeImportacaoEntity(origem.ambienteId(), origem.fonte(),
                    origem.documento(), (short) origem.linha(), null, origem.lancamentoId(),
                    origem.casada()));
        } catch (DataIntegrityViolationException linhaRepetida) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    @Override
    public Set<String> documentosLancados(Long ambienteId, TipoDeDocumento fonte,
            Collection<String> documentos) {
        return documentos.isEmpty()
                ? Set.of()
                : Set.copyOf(jpa.documentos(ambienteId, fonte, documentos));
    }

    @Override
    public List<Long> lancamentosDaCompra(Long ambienteId, String compra) {
        return jpa.lancamentosDaCompra(ambienteId, compra);
    }

    @Override
    public Set<Long> lancamentosComOrigem(Long ambienteId, Collection<Long> lancamentoIds) {
        return lancamentoIds.isEmpty()
                ? Set.of()
                : Set.copyOf(jpa.comOrigem(ambienteId, lancamentoIds));
    }

    @Override
    public List<OrigemDeImportacao> documentosDosLancamentos(Long ambienteId,
            Collection<Long> lancamentoIds) {
        return lancamentoIds.isEmpty()
                ? List.of()
                : jpa.dosLancamentos(ambienteId, lancamentoIds);
    }

    @Override
    public void gravarDoOfx(Long ambienteId, String chave, String compra, Long lancamentoId,
            boolean casada) {
        try {
            jpa.saveAndFlush(new OrigemDeImportacaoEntity(ambienteId, TipoDeDocumento.OFX_CARTAO,
                    chave, (short) 1, compra, lancamentoId, casada));
        } catch (DataIntegrityViolationException linhaRepetida) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    @Override
    public void gravarIgnoradaDoOfx(Long ambienteId, String chave) {
        try {
            jpa.saveAndFlush(OrigemDeImportacaoEntity.ignoradaDoOfx(ambienteId, chave));
        } catch (DataIntegrityViolationException linhaRepetida) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    @Override
    public Set<String> documentosIgnorados(Long ambienteId, Collection<String> documentos) {
        return documentos.isEmpty()
                ? Set.of()
                : Set.copyOf(jpa.ignorados(ambienteId, TipoDeDocumento.OFX_CARTAO, documentos));
    }
}
