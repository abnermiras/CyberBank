package br.com.cyberbank.importacao.dominio;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface ExtratoImportadoRepository {

    Map<String, EstadoDaLinhaDeExtrato> estados(Long ambienteId, Collection<String> chaves);

    Set<Long> lancamentosVinculados(Long ambienteId, Collection<Long> lancamentoIds);

    void gravar(Long ambienteId, Long contaId, String chave, List<Long> lancamentoIds);

    void gravarIgnorada(Long ambienteId, Long contaId, String chave);
}
