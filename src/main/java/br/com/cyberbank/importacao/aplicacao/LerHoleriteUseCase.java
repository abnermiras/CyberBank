package br.com.cyberbank.importacao.aplicacao;

import java.util.Set;

import br.com.cyberbank.importacao.dominio.HoleriteGateway;
import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerHoleriteUseCase {

    private final HoleriteGateway holerites;
    private final OrigemRepository origens;

    public LerHoleriteUseCase(HoleriteGateway holerites, OrigemRepository origens) {
        this.holerites = holerites;
        this.origens = origens;
    }

    @Transactional(readOnly = true)
    public LeituraDeHolerite executar(Long ambienteId, byte[] arquivo) {
        HoleriteLido lido = holerites.ler(arquivo);
        Set<Integer> lancadas = origens.linhasLancadas(ambienteId, TipoDeDocumento.HOLERITE,
                lido.identidade().digitos());
        return new LeituraDeHolerite(lido, lido.itensForaDe(lancadas), lido.valorLancado(lancadas));
    }
}
