package br.com.cyberbank.importacao.aplicacao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.importacao.dominio.ItemImportado;
import br.com.cyberbank.importacao.dominio.LoteParaLancar;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.lancamento.aplicacao.LancarUseCase;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.meio.dominio.TipoDeMeio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LancarItensUseCase {

    public record ItemLancado(String documento, int linha, Lancamento lancamento) {
    }

    private final OrigemRepository origens;
    private final MeioRepository meios;
    private final LancarUseCase lancar;
    private final DiaLocal diaLocal;

    public LancarItensUseCase(OrigemRepository origens, MeioRepository meios,
            LancarUseCase lancar, DiaLocal diaLocal) {
        this.origens = origens;
        this.meios = meios;
        this.lancar = lancar;
        this.diaLocal = diaLocal;
    }

    @Transactional
    public List<ItemLancado> executar(Long ambienteId, Long autorId, LoteParaLancar lote) {
        Meio meio = meios.buscarAcessivel(lote.meioId(), ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (meio.tipo() != TipoDeMeio.BOLETO) {
            throw new RegraDeDominioException(CodigoDeErro.MEIO_NAO_E_BOLETO);
        }

        lote.exigirNenhumaLancada(lote.documentos().stream().collect(Collectors.toMap(
                documento -> documento,
                documento -> origens.linhasLancadas(ambienteId, lote.tipo(), documento))));

        LocalDate hoje = diaLocal.hoje();
        List<ItemLancado> lancados = new ArrayList<>();
        for (LoteParaLancar.Linha linha : lote.linhas()) {
            ItemImportado item = linha.item();
            Lancamento lancamento = lancar.executar(ambienteId, autorId, meio.id(),
                    linha.categoriaId(), item.credito() ? Sentido.ENTRADA : Sentido.SAIDA,
                    item.valorSemSinal(), lote.dataEvento(linha, hoje), null, item.descricao(),
                    null);
            origens.gravar(lote.origemDe(ambienteId, linha, lancamento.id()));
            lancados.add(new ItemLancado(linha.documento().digitos(), item.linha(),
                    lancamento));
        }
        return List.copyOf(lancados);
    }
}
