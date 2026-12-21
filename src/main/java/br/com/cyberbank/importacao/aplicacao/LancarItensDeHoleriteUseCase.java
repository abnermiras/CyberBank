package br.com.cyberbank.importacao.aplicacao;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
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
        Map<Long, Meio> meiosDoLote = lote.meios().stream().collect(Collectors.toMap(
                Function.identity(),
                meioId -> meioDaContaCorrente(meioId, ambienteId)));

        lote.exigirNenhumaLancada(lote.documentos().stream().collect(Collectors.toMap(
                documento -> documento,
                documento -> origens.linhasLancadas(ambienteId, TipoDeDocumento.HOLERITE,
                        documento))));

        List<LancarItensUseCase.ItemLancado> lancados = new ArrayList<>();
        for (LoteDeHolerite.Linha linha : lote.linhas()) {
            Sentido sentido = switch (linha.sentido()) {
                case ENTRADA -> Sentido.ENTRADA;
                case SAIDA -> Sentido.SAIDA;
            };
            Lancamento lancamento = lancar.executar(ambienteId, autorId,
                    meiosDoLote.get(linha.meioId()).id(), linha.categoriaId(), sentido,
                    linha.valorCentavos(), linha.dataEvento(), null, linha.descricao(), null);
            origens.gravar(lote.origemDe(ambienteId, linha, lancamento.id()));
            lancados.add(new LancarItensUseCase.ItemLancado(linha.documento().digitos(),
                    linha.linha(), lancamento));
        }
        return List.copyOf(lancados);
    }

    private Meio meioDaContaCorrente(Long meioId, Long ambienteId) {
        Meio meio = meios.buscarAcessivel(meioId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!meio.tipo().servePara(CONTA_CORRENTE)) {
            throw new RegraDeDominioException(CodigoDeErro.MEIO_FORA_DA_CONTA_CORRENTE);
        }
        return meio;
    }
}
