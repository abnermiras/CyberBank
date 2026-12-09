package br.com.cyberbank.recorrencia.aplicacao;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.fatura.aplicacao.NumerosDasFaturas;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.fatura.dominio.NumerosDaFatura;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.recorrencia.dominio.Parcelamento;
import br.com.cyberbank.recorrencia.dominio.ParcelamentoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PreverCorrecaoDoParcelamentoUseCase {

    public record FaturaQueMuda(Long faturaId, YearMonth competencia, String status, boolean paga,
                                long totalAntes, long totalDepois, long diferenca) {
    }

    public record Previa(long valorAntes, long valorDepois, List<FaturaQueMuda> faturas) {
    }

    private final ParcelamentoRepository parcelamentos;
    private final LancamentoRepository lancamentos;
    private final FaturaRepository faturas;
    private final NumerosDasFaturas numeros;

    public PreverCorrecaoDoParcelamentoUseCase(ParcelamentoRepository parcelamentos,
            LancamentoRepository lancamentos, FaturaRepository faturas,
            NumerosDasFaturas numeros) {
        this.parcelamentos = parcelamentos;
        this.lancamentos = lancamentos;
        this.faturas = faturas;
        this.numeros = numeros;
    }

    @Transactional(readOnly = true)
    public Previa executar(Long ambienteId, Long parcelamentoId, Long novoValorDaCompra) {
        Parcelamento antes = parcelamentos.buscarDoAmbiente(parcelamentoId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        Parcelamento depois = antes.corrigido(novoValorDaCompra, null, null);

        List<Lancamento> atuais = lancamentos.listarDoParcelamento(parcelamentoId, ambienteId);
        List<Long> diferencas = depois.diferencasPara(
                atuais.stream().map(Lancamento::valorCentavos).toList());

        Map<Long, Long> porFatura = new LinkedHashMap<>();
        for (int indice = 0; indice < diferencas.size(); indice++) {
            Long faturaId = atuais.get(indice).faturaId();
            if (faturaId != null && diferencas.get(indice) != 0) {
                porFatura.merge(faturaId, diferencas.get(indice), Long::sum);
            }
        }

        List<FaturaQueMuda> mudam = new ArrayList<>(porFatura.size());
        porFatura.forEach((faturaId, diferenca) -> {
            if (diferenca == 0) {
                return;
            }
            Fatura fatura = faturas.buscarAcessivel(faturaId)
                    .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
            NumerosDaFatura daFatura = numeros.de(fatura).numeros();
            mudam.add(new FaturaQueMuda(fatura.id(), fatura.competencia(), fatura.status().name(),
                    daFatura.pagoCentavos() > 0, daFatura.totalCentavos(),
                    daFatura.totalCentavos() + diferenca, diferenca));
        });
        mudam.sort(Comparator.comparing(FaturaQueMuda::competencia));

        return new Previa(antes.valorDaCompraCentavos(), depois.valorDaCompraCentavos(),
                List.copyOf(mudam));
    }
}
