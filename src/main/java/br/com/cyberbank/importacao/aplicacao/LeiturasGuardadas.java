package br.com.cyberbank.importacao.aplicacao;

import java.util.Optional;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.DocumentoImportadoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Component;

@Component
public class LeiturasGuardadas {

    private final DocumentoImportadoRepository documentos;

    public LeiturasGuardadas(DocumentoImportadoRepository documentos) {
        this.documentos = documentos;
    }

    public DocumentoImportado guardar(Long ambienteId, DocumentoImportado lido) {
        Optional<DocumentoImportado> anterior = switch (lido.fonte()) {
            case BOLETO_CONDOMINIO_NEON, HOLERITE -> documentos.buscarPorIdentidade(ambienteId,
                    lido.fonte(), lido.identidade());
            case OFX_CARTAO -> documentos.buscarFaturaComMaisLinhasEmComum(ambienteId,
                    lido.contaId(), lido.chaves());
            case OFX_CONTA -> documentos.buscarExtratoQueComecaEm(ambienteId, lido.contaId(),
                    lido.de());
        };
        return documentos.salvar(ambienteId, anterior.map(lido::noLugarDe).orElse(lido));
    }

    public DocumentoImportado exigir(Long ambienteId, Long id, TipoDeDocumento fonte) {
        return documentos.buscar(ambienteId, id)
                .filter(documento -> documento.fonte() == fonte)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
    }
}
