package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DocumentoImportadoRepository {

    DocumentoImportado salvar(Long ambienteId, DocumentoImportado documento);

    Optional<DocumentoImportado> buscar(Long ambienteId, Long id);

    List<DocumentoImportado> listar(Long ambienteId);

    Optional<DocumentoImportado> buscarPorIdentidade(Long ambienteId, TipoDeDocumento fonte,
            String identidade);

    Optional<DocumentoImportado> buscarFaturaComMaisLinhasEmComum(Long ambienteId, Long contaId,
            Collection<String> chaves);

    Optional<DocumentoImportado> buscarExtratoQueComecaEm(Long ambienteId, Long contaId,
            LocalDate de);

    void marcarIgnoradas(Long ambienteId, Long id, Collection<Integer> posicoes, boolean ignorada);

    void remover(Long ambienteId, Long id);
}
