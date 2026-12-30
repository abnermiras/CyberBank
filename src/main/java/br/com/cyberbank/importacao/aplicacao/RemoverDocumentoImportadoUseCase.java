package br.com.cyberbank.importacao.aplicacao;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.DocumentoImportadoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RemoverDocumentoImportadoUseCase {

    private final DocumentoImportadoRepository documentos;

    public RemoverDocumentoImportadoUseCase(DocumentoImportadoRepository documentos) {
        this.documentos = documentos;
    }

    @Transactional
    public void executar(Long ambienteId, Long documentoId) {
        if (documentos.buscar(ambienteId, documentoId).isEmpty()) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
        documentos.remover(ambienteId, documentoId);
    }
}
