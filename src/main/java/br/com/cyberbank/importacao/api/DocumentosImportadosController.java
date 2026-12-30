package br.com.cyberbank.importacao.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.importacao.aplicacao.DocumentoNaLista;
import br.com.cyberbank.importacao.aplicacao.IgnorarLinhasDoDocumentoUseCase;
import br.com.cyberbank.importacao.aplicacao.ListarDocumentosImportadosUseCase;
import br.com.cyberbank.importacao.aplicacao.RemoverDocumentoImportadoUseCase;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/importacoes/documentos")
public class DocumentosImportadosController {

    public record DocumentosResponse(List<DocumentoResponse> itens) {
    }

    public record DocumentoResponse(Long id, TipoDeDocumento tipo, Long contaId,
            String referencia, LocalDate data, LocalDate de, LocalDate ate, Long valor, int linhas,
            int resolvidas, int pendentes, Instant lidoEm) {
    }

    public record IgnoradasRequest(List<Integer> linhas, Boolean ignorada) {
    }

    private final ListarDocumentosImportadosUseCase listar;
    private final IgnorarLinhasDoDocumentoUseCase ignorar;
    private final RemoverDocumentoImportadoUseCase remover;

    public DocumentosImportadosController(ListarDocumentosImportadosUseCase listar,
            IgnorarLinhasDoDocumentoUseCase ignorar, RemoverDocumentoImportadoUseCase remover) {
        this.listar = listar;
        this.ignorar = ignorar;
        this.remover = remover;
    }

    @GetMapping
    public DocumentosResponse listar(@PathVariable Long ambienteId) {
        return new DocumentosResponse(listar.executar(ambienteId).stream()
                .map(DocumentosImportadosController::paraResposta)
                .toList());
    }

    @PutMapping("/{documentoId}/ignoradas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ignorar(@PathVariable Long ambienteId, @PathVariable Long documentoId,
            @RequestBody IgnoradasRequest requisicao) {
        ignorar.executar(ambienteId, documentoId, requisicao.linhas(), requisicao.ignorada());
    }

    @DeleteMapping("/{documentoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Long ambienteId, @PathVariable Long documentoId) {
        remover.executar(ambienteId, documentoId);
    }

    private static DocumentoResponse paraResposta(DocumentoNaLista item) {
        return new DocumentoResponse(item.documento().id(), item.documento().fonte(),
                item.documento().contaId(), item.documento().referencia(),
                item.documento().data(), item.documento().de(), item.documento().ate(),
                item.documento().valorCentavos(), item.linhas(), item.resolvidas(),
                item.pendentes(), item.documento().lidoEm());
    }
}
