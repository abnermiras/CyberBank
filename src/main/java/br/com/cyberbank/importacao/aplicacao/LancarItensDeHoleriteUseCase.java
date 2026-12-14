package br.com.cyberbank.importacao.aplicacao;

import java.util.ArrayList;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.LinhaDeHolerite;
import br.com.cyberbank.importacao.dominio.LoteDeHolerite;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.aplicacao.LancarUseCase;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LancarItensDeHoleriteUseCase {

    private static final String CONTA_CORRENTE = "CORRENTE";

    private final OrigemRepository origens;
    private final MeioRepository meios;
    private final LancarUseCase lancar;

    public LancarItensDeHoleriteUseCase(OrigemRepository origens, MeioRepository meios,
            LancarUseCase lancar) {
        this.origens = origens;
        this.meios = meios;
        this.lancar = lancar;
    }

    @Transactional
    public List<LancarItensUseCase.ItemLancado> executar(Long ambienteId, Long autorId,
            LoteDeHolerite lote) {
        Meio meio = meios.buscarAcessivel(lote.meioId(), ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!meio.tipo().servePara(CONTA_CORRENTE)) {
            throw new RegraDeDominioException(CodigoDeErro.MEIO_FORA_DA_CONTA_CORRENTE);
        }

        lote.exigirNenhumaLancada(origens.linhasLancadas(ambienteId, TipoDeDocumento.HOLERITE,
                lote.documento().digitos()));

        Sentido sentido = switch (lote.sentido()) {
            case ENTRADA -> Sentido.ENTRADA;
            case SAIDA -> Sentido.SAIDA;
        };
        List<LancarItensUseCase.ItemLancado> lancados = new ArrayList<>();
        for (LinhaDeHolerite item : lote.itens()) {
            Lancamento lancamento = lancar.executar(ambienteId, autorId, meio.id(),
                    lote.categoriaId(), sentido, item.valorCentavos(), lote.dataEvento(), null,
                    item.descricao(), null);
            origens.gravar(lote.origemDe(ambienteId, item, lancamento.id()));
            lancados.add(new LancarItensUseCase.ItemLancado(lote.documento().digitos(),
                    item.linha(), lancamento));
        }
        return List.copyOf(lancados);
    }
}
