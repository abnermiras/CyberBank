package br.com.cyberbank.importacao.aplicacao;

import java.util.Set;

import br.com.cyberbank.importacao.dominio.DocumentoGateway;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerDocumentoUseCase {

    private final DocumentoGateway documentos;
    private final OrigemRepository origens;

    public LerDocumentoUseCase(DocumentoGateway documentos, OrigemRepository origens) {
        this.documentos = documentos;
        this.origens = origens;
    }

    @Transactional(readOnly = true)
    public LeituraDeDocumento executar(Long ambienteId, TipoDeDocumento tipo, byte[] arquivo) {
        DocumentoLido lido = documentos.ler(TipoDeDocumento.exigido(tipo), arquivo);
        Set<Integer> lancadas = origens.linhasLancadas(ambienteId, lido.tipo(), lido.identidade());
        return new LeituraDeDocumento(lido, lido.itensForaDe(lancadas), lido.valorLancado(lancadas));
    }
}
