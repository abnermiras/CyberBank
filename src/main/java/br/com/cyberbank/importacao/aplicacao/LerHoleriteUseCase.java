package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.HoleriteGateway;
import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerHoleriteUseCase {

    private final HoleriteGateway holerites;
    private final ContaRepository contas;
    private final OrigemRepository origens;
    private final LeiturasGuardadas leituras;
    private final LinhasResolvidas resolvidas;
    private final Clock relogio;

    public LerHoleriteUseCase(HoleriteGateway holerites, ContaRepository contas,
            OrigemRepository origens, LeiturasGuardadas leituras, LinhasResolvidas resolvidas,
            Clock relogio) {
        this.holerites = holerites;
        this.contas = contas;
        this.origens = origens;
        this.leituras = leituras;
        this.resolvidas = resolvidas;
        this.relogio = relogio;
    }

    @Transactional
    public LeituraDeHolerite executar(Long ambienteId, Long contaId, byte[] arquivo) {
        if (contaId == null) {
            throw new ValidacaoException(List.of(
                    new ErroDeValidacao("contaId", "OBRIGATORIO", "Escolha a conta.")));
        }
        LerExtratoOfxUseCase.contaCorrente(contas, ambienteId, contaId);
        return montar(ambienteId, leituras.guardar(ambienteId,
                DocumentoImportado.de(contaId, holerites.ler(arquivo), relogio.instant())));
    }

    @Transactional(readOnly = true)
    public LeituraDeHolerite reabrir(Long ambienteId, Long documentoId) {
        DocumentoImportado guardado = leituras.exigir(ambienteId, documentoId,
                TipoDeDocumento.HOLERITE);
        LerExtratoOfxUseCase.correnteAcessivel(contas, ambienteId, guardado.contaId());
        return montar(ambienteId, guardado);
    }

    private LeituraDeHolerite montar(Long ambienteId, DocumentoImportado guardado) {
        HoleriteLido lido = guardado.comoHolerite();
        Set<Integer> lancadas = origens.linhasLancadas(ambienteId, TipoDeDocumento.HOLERITE,
                guardado.identidade());
        Map<Integer, LinhasResolvidas.Resolucao> resolucoes =
                resolvidas.doPdf(ambienteId, guardado);
        return new LeituraDeHolerite(guardado.id(), guardado.contaId(), lido,
                lido.itensForaDe(resolucoes.keySet()), lido.valorLancado(lancadas),
                resolvidas.detalhar(ambienteId, guardado, resolucoes));
    }
}
