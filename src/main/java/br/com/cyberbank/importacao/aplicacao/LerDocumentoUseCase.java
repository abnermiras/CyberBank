package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.DocumentoGateway;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerDocumentoUseCase {

    private final DocumentoGateway documentos;
    private final ContaRepository contas;
    private final OrigemRepository origens;
    private final LeiturasGuardadas leituras;
    private final LinhasResolvidas resolvidas;
    private final Clock relogio;

    public LerDocumentoUseCase(DocumentoGateway documentos, ContaRepository contas,
            OrigemRepository origens, LeiturasGuardadas leituras, LinhasResolvidas resolvidas,
            Clock relogio) {
        this.documentos = documentos;
        this.contas = contas;
        this.origens = origens;
        this.leituras = leituras;
        this.resolvidas = resolvidas;
        this.relogio = relogio;
    }

    @Transactional
    public LeituraDeDocumento executar(Long ambienteId, TipoDeDocumento tipo, Long contaId,
            byte[] arquivo) {
        exigirTipoEConta(tipo, contaId);
        LerExtratoOfxUseCase.contaCorrente(contas, ambienteId, contaId);
        DocumentoLido lido = documentos.ler(tipo, arquivo);
        return montar(ambienteId, leituras.guardar(ambienteId,
                DocumentoImportado.de(contaId, lido, relogio.instant())));
    }

    @Transactional(readOnly = true)
    public LeituraDeDocumento reabrir(Long ambienteId, Long documentoId) {
        DocumentoImportado guardado = leituras.exigir(ambienteId, documentoId,
                TipoDeDocumento.BOLETO_CONDOMINIO_NEON);
        LerExtratoOfxUseCase.correnteAcessivel(contas, ambienteId, guardado.contaId());
        return montar(ambienteId, guardado);
    }

    private LeituraDeDocumento montar(Long ambienteId, DocumentoImportado guardado) {
        DocumentoLido lido = guardado.comoBoleto();
        Set<Integer> lancadas = origens.linhasLancadas(ambienteId, guardado.fonte(),
                guardado.identidade());
        Map<Integer, LinhasResolvidas.Resolucao> resolucoes =
                resolvidas.doPdf(ambienteId, guardado);
        return new LeituraDeDocumento(guardado.id(), guardado.contaId(), lido,
                lido.itensForaDe(resolucoes.keySet()), lido.valorLancado(lancadas),
                resolvidas.detalhar(ambienteId, guardado, resolucoes));
    }

    private static void exigirTipoEConta(TipoDeDocumento tipo, Long contaId) {
        List<ErroDeValidacao> erros = new ArrayList<>();
        if (tipo == null) {
            erros.add(new ErroDeValidacao("tipo", "OBRIGATORIO", "Escolha o tipo do documento."));
        }
        if (contaId == null) {
            erros.add(new ErroDeValidacao("contaId", "OBRIGATORIO", "Escolha a conta."));
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
    }
}
