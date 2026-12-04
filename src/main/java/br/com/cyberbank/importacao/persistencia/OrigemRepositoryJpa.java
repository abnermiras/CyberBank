package br.com.cyberbank.importacao.persistencia;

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
    public void gravar(OrigemDeImportacao origem) {
        try {
            jpa.saveAndFlush(new OrigemDeImportacaoEntity(origem.ambienteId(), origem.fonte(),
                    origem.documento(), (short) origem.linha(), origem.lancamentoId()));
        } catch (DataIntegrityViolationException linhaRepetida) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }
}
