package br.com.cyberbank.importacao.aplicacao;

import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.DocumentoImportadoRepository;
import br.com.cyberbank.importacao.dominio.OrigemRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IgnorarLinhasDoDocumentoUseCase {

    private final DocumentoImportadoRepository documentos;
    private final OrigemRepository origens;

    public IgnorarLinhasDoDocumentoUseCase(DocumentoImportadoRepository documentos,
            OrigemRepository origens) {
        this.documentos = documentos;
        this.origens = origens;
    }

    @Transactional
    public void executar(Long ambienteId, Long documentoId, List<Integer> linhas,
            Boolean ignorada) {
        DocumentoImportado documento = documentos.buscar(ambienteId, documentoId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        Set<Integer> lancadas = documento.identidade() == null
                ? Set.of()
                : origens.linhasLancadas(ambienteId, documento.fonte(), documento.identidade());
        documentos.marcarIgnoradas(ambienteId, documentoId,
                documento.posicoesParaIgnorar(linhas, ignorada, lancadas), ignorada);
    }
}
