package br.com.cyberbank.importacao.persistencia;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.DocumentoImportadoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentoImportadoRepositoryJpa implements DocumentoImportadoRepository {

    private final DocumentoImportadoJpa documentos;
    private final LinhaImportadaJpa linhas;

    DocumentoImportadoRepositoryJpa(DocumentoImportadoJpa documentos, LinhaImportadaJpa linhas) {
        this.documentos = documentos;
        this.linhas = linhas;
    }

    @Override
    public DocumentoImportado salvar(Long ambienteId, DocumentoImportado documento) {
        DocumentoImportadoEntity entidade = documento.id() == null
                ? new DocumentoImportadoEntity(ambienteId)
                : documentos.findByIdAndAmbienteId(documento.id(), ambienteId).orElseThrow();
        entidade.copiar(documento);
        Long id = documentos.saveAndFlush(entidade).id();
        if (documento.id() != null) {
            linhas.apagarDoDocumento(ambienteId, id);
        }
        return entidade.paraDominio(linhas.saveAllAndFlush(documento.linhas().stream()
                .map(linha -> new LinhaImportadaEntity(ambienteId, id, linha))
                .toList()));
    }

    @Override
    public Optional<DocumentoImportado> buscar(Long ambienteId, Long id) {
        return documentos.findByIdAndAmbienteId(id, ambienteId)
                .map(entidade -> comLinhas(ambienteId, entidade));
    }

    @Override
    public List<DocumentoImportado> listar(Long ambienteId) {
        Map<Long, List<LinhaImportadaEntity>> porDocumento = linhas
                .findByAmbienteIdOrderByDocumentoIdAscPosicaoAsc(ambienteId).stream()
                .collect(Collectors.groupingBy(LinhaImportadaEntity::documentoId));
        return documentos.findByAmbienteId(ambienteId).stream()
                .map(entidade -> entidade.paraDominio(
                        porDocumento.getOrDefault(entidade.id(), List.of())))
                .toList();
    }

    @Override
    public Optional<DocumentoImportado> buscarPorIdentidade(Long ambienteId,
            TipoDeDocumento fonte, String identidade) {
        return documentos.findByAmbienteIdAndFonteAndIdentidade(ambienteId, fonte, identidade)
                .map(entidade -> comLinhas(ambienteId, entidade));
    }

    @Override
    public Optional<DocumentoImportado> buscarFaturaComMaisLinhasEmComum(Long ambienteId,
            Long contaId, Collection<String> chaves) {
        return chaves.isEmpty()
                ? Optional.empty()
                : documentos.comLinhasEmComum(ambienteId, TipoDeDocumento.OFX_CARTAO, contaId,
                                chaves, Limit.of(1)).stream()
                        .findFirst()
                        .flatMap(id -> buscar(ambienteId, id));
    }

    @Override
    public Optional<DocumentoImportado> buscarExtratoQueComecaEm(Long ambienteId, Long contaId,
            LocalDate de) {
        return documentos.findByAmbienteIdAndFonteAndContaIdAndDe(ambienteId,
                        TipoDeDocumento.OFX_CONTA, contaId, de)
                .map(entidade -> comLinhas(ambienteId, entidade));
    }

    @Override
    public void marcarIgnoradas(Long ambienteId, Long id, Collection<Integer> posicoes,
            boolean ignorada) {
        linhas.marcar(ambienteId, id, posicoes, ignorada);
    }

    @Override
    public void remover(Long ambienteId, Long id) {
        documentos.apagar(ambienteId, id);
    }

    private DocumentoImportado comLinhas(Long ambienteId, DocumentoImportadoEntity entidade) {
        return entidade.paraDominio(linhas
                .findByAmbienteIdAndDocumentoIdOrderByPosicao(ambienteId, entidade.id()));
    }
}
