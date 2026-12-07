package br.com.cyberbank.lancamento.aplicacao;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.aplicacao.ContaComSaldo;
import br.com.cyberbank.conta.aplicacao.ListarContasUseCase;
import br.com.cyberbank.fatura.aplicacao.NumerosDasFaturas;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.lancamento.dominio.JanelaDoPrevisto;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo;
import br.com.cyberbank.lancamento.dominio.ResumoDoMes;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.TotalNoMes;
import br.com.cyberbank.lancamento.dominio.TotalPorSentido;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResumirMesUseCase {

    private static final int PROXIMOS_NO_HORIZONTE = 8;

    private final LancamentoRepository lancamentos;
    private final ListarContasUseCase listarContas;
    private final CategoriasDoRelatorio categoriasDoRelatorio;
    private final NumerosDasFaturas numerosDasFaturas;
    private final FaturaRepository faturas;
    private final DiaLocal diaLocal;

    public ResumirMesUseCase(LancamentoRepository lancamentos, ListarContasUseCase listarContas,
            CategoriasDoRelatorio categoriasDoRelatorio, NumerosDasFaturas numerosDasFaturas,
            FaturaRepository faturas, DiaLocal diaLocal) {
        this.lancamentos = lancamentos;
        this.listarContas = listarContas;
        this.categoriasDoRelatorio = categoriasDoRelatorio;
        this.numerosDasFaturas = numerosDasFaturas;
        this.faturas = faturas;
        this.diaLocal = diaLocal;
    }

    @Transactional(readOnly = true)
    public ResumoDoMes executar(Long ambienteId, YearMonth mes) {
        LocalDate hoje = diaLocal.hoje();
        LocalDate primeiroDia = mes.atDay(1);
        LocalDate ultimoDia = mes.atEndOfMonth();

        List<ContaComSaldo> contas = listarContas.executar(ambienteId, true);
        Set<Long> deFluxo = idsDe(contas, conta -> conta.conta().entraNoFluxoDeCaixa());
        Set<Long> deCaixa = idsDe(contas, conta -> conta.conta().entraEmCaixa());
        Set<Long> foraDoFluxo = idsDe(contas, conta -> !conta.conta().entraNoFluxoDeCaixa());

        long emCaixa = somar(contas, conta -> conta.conta().entraEmCaixa());
        long guardado = somar(contas, conta -> !conta.conta().entraNoFluxoDeCaixa());
        long patrimonio = somar(contas, conta -> true);

        Map<Long, RelatorioDoMes.CategoriaDoRelatorio> categorias =
                categoriasDoRelatorio.doAmbiente(ambienteId);

        Map<Long, YearMonth> competencias = faturas.competenciasVisiveisEntre(mes, mes);
        List<RelatorioDoMes.Bucket> buckets = RelatorioDoPeriodo.naCompetencia(
                        lancamentos.somarPorCompetencia(ambienteId, primeiroDia, ultimoDia,
                                competencias.keySet(), deFluxo),
                        competencias).stream()
                .filter(noMes -> noMes.mes().equals(mes))
                .map(RelatorioDoPeriodo.BucketNoMes::bucket)
                .toList();

        JanelaDoPrevisto janela = JanelaDoPrevisto.doMes(hoje, mes);
        Map<Sentido, Long> previstos = lancamentos
                .somarPrevistos(ambienteId, janela.de(), janela.ate(), deCaixa).stream()
                .collect(Collectors.toMap(TotalPorSentido::sentido, TotalPorSentido::totalCentavos));

        return new ResumoDoMes(
                primeiroDia,
                ultimoDia,
                hoje,
                emCaixa,
                guardado,
                patrimonio,
                previstos.getOrDefault(Sentido.SAIDA, 0L),
                previstos.getOrDefault(Sentido.ENTRADA, 0L),
                numerosDasFaturas.aPagarDasQueVencemEntre(ambienteId, janela.de(), janela.ate()),
                RelatorioDoMes.somarSentido(buckets, categorias, Sentido.ENTRADA),
                RelatorioDoMes.somarSentido(buckets, categorias, Sentido.SAIDA),
                lancamentos.somarAportesPorMes(ambienteId, primeiroDia, ultimoDia, foraDoFluxo)
                        .stream().mapToLong(TotalNoMes::totalCentavos).sum(),
                lancamentos.contarPendencias(ambienteId),
                RelatorioDoMes.gastoPorCategoria(buckets, categorias),
                lancamentos.listarPrevistosAte(ambienteId, janela.de(), janela.ate(),
                        deCaixa, PROXIMOS_NO_HORIZONTE));
    }

    private static long somar(List<ContaComSaldo> contas, Predicate<ContaComSaldo> criterio) {
        return contas.stream().filter(criterio)
                .mapToLong(ContaComSaldo::saldoRealizadoCentavos).sum();
    }

    private static Set<Long> idsDe(List<ContaComSaldo> contas, Predicate<ContaComSaldo> criterio) {
        return contas.stream().filter(criterio).map(conta -> conta.conta().id())
                .collect(Collectors.toSet());
    }
}
