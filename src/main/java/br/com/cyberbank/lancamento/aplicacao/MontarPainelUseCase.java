package br.com.cyberbank.lancamento.aplicacao;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.aplicacao.ContaComSaldo;
import br.com.cyberbank.conta.aplicacao.ListarContasUseCase;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.lancamento.dominio.ComparacaoComAMedia;
import br.com.cyberbank.lancamento.dominio.CompetenciaDoGasto;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.CategoriaDoRelatorio;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo.BucketNoMes;
import br.com.cyberbank.lancamento.dominio.TotalNoMes;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MontarPainelUseCase {

    public static final int PERIODO_MAXIMO_EM_MESES = 36;
    public static final int MESES_POR_PADRAO = 12;
    private static final int MAIORES_GASTOS = 10;

    private final LancamentoRepository lancamentos;
    private final ListarContasUseCase listarContas;
    private final CategoriasDoRelatorio categoriasDoRelatorio;
    private final FaturaRepository faturas;
    private final DiaLocal diaLocal;

    public MontarPainelUseCase(LancamentoRepository lancamentos, ListarContasUseCase listarContas,
            CategoriasDoRelatorio categoriasDoRelatorio, FaturaRepository faturas,
            DiaLocal diaLocal) {
        this.lancamentos = lancamentos;
        this.listarContas = listarContas;
        this.categoriasDoRelatorio = categoriasDoRelatorio;
        this.faturas = faturas;
        this.diaLocal = diaLocal;
    }

    public YearMonth mesCorrente() {
        return YearMonth.from(diaLocal.hoje());
    }

    public YearMonth focoPadrao(YearMonth de, YearMonth ate) {
        return ate.equals(mesCorrente()) && de.isBefore(ate) ? ate.minusMonths(1) : ate;
    }

    @Transactional(readOnly = true)
    public Painel executar(Long ambienteId, YearMonth de, YearMonth ate, YearMonth foco) {
        LocalDate hoje = diaLocal.hoje();
        YearMonth corrente = YearMonth.from(hoje);
        List<YearMonth> meses = mesesEntre(de, ate);

        List<Conta> contas = listarContas.executar(ambienteId, true).stream()
                .map(ContaComSaldo::conta).toList();
        Set<Long> deFluxo = idsDe(contas, Conta::entraNoFluxoDeCaixa);
        Set<Long> foraDoFluxo = idsDe(contas, conta -> !conta.entraNoFluxoDeCaixa());

        Map<Long, CategoriaDoRelatorio> categorias = categoriasDoRelatorio.doAmbiente(ambienteId);

        YearMonth inicioDaLeitura = oMaisAntigo(de, ComparacaoComAMedia.inicioDaJanela(foco));
        Map<Long, YearMonth> competencias = faturas.competenciasVisiveisEntre(inicioDaLeitura, ate);
        List<BucketNoMes> buckets = RelatorioDoPeriodo.naCompetencia(
                lancamentos.somarPorCompetencia(ambienteId, inicioDaLeitura.atDay(1),
                        ate.atEndOfMonth(), competencias.keySet(), deFluxo),
                competencias);

        Map<YearMonth, Long> aportes = lancamentos.somarAportesPorMes(ambienteId,
                        de.atDay(1), ate.atEndOfMonth(), foraDoFluxo).stream()
                .collect(Collectors.toMap(TotalNoMes::mes, TotalNoMes::totalCentavos));

        List<Painel.MesDoPainel> mesesDoPainel = new ArrayList<>();
        for (RelatorioDoPeriodo.Mes mes : RelatorioDoPeriodo.serie(meses, buckets, categorias)) {
            Saldos saldos = saldosNoFim(ambienteId, contas, mes.mes(), hoje);
            mesesDoPainel.add(new Painel.MesDoPainel(mes.mes(), mes.mes().equals(corrente),
                    mes.entrouCentavos(), mes.saiuCentavos(), aportes.getOrDefault(mes.mes(), 0L),
                    saldos == null ? null : saldos.emCaixa(),
                    saldos == null ? null : saldos.guardado(),
                    saldos == null ? null : saldos.patrimonio()));
        }

        Saldos antes = saldosNoFim(ambienteId, contas, de.minusMonths(1), hoje);

        ComparacaoComAMedia.Resultado comparacao = ComparacaoComAMedia.calcular(foco,
                lancamentos.primeiraDataEfeito(ambienteId).map(YearMonth::from).orElse(null),
                RelatorioDoPeriodo.gastoPorMes(buckets, categorias));

        Map<Long, YearMonth> competenciasDoPeriodo = competencias.entrySet().stream()
                .filter(entrada -> !entrada.getValue().isBefore(de))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<Long> deSistema = categorias.values().stream()
                .filter(CategoriaDoRelatorio::sistema)
                .map(CategoriaDoRelatorio::id)
                .collect(Collectors.toSet());
        List<Painel.GastoNoMes> maiores = lancamentos.maioresGastos(ambienteId, de.atDay(1),
                        ate.atEndOfMonth(), competenciasDoPeriodo.keySet(), deFluxo, deSistema,
                        MAIORES_GASTOS).stream()
                .map(lancamento -> new Painel.GastoNoMes(lancamento, CompetenciaDoGasto.de(
                        lancamento.faturaId() == null ? null
                                : competenciasDoPeriodo.get(lancamento.faturaId()),
                        lancamento.dataEfeito())))
                .toList();

        return new Painel(de, ate, foco, hoje, mesesDoPainel,
                RelatorioDoPeriodo.categorias(meses, buckets, categorias), comparacao, maiores,
                antes == null ? null : antes.patrimonio());
    }

    private record Saldos(long emCaixa, long guardado, long patrimonio) {
    }

    private Saldos saldosNoFim(Long ambienteId, List<Conta> contas, YearMonth mes, LocalDate hoje) {
        if (mes.atDay(1).isAfter(hoje)) {
            return null;
        }
        LocalDate dia = mes.atEndOfMonth().isAfter(hoje) ? hoje : mes.atEndOfMonth();
        Map<Long, Long> saldos = listarContas.saldosRealizadosEm(ambienteId, contas, dia);
        return new Saldos(
                somar(contas, saldos, Conta::entraEmCaixa),
                somar(contas, saldos, conta -> !conta.entraNoFluxoDeCaixa()),
                somar(contas, saldos, conta -> true));
    }

    private static long somar(List<Conta> contas, Map<Long, Long> saldos, Predicate<Conta> criterio) {
        return contas.stream().filter(criterio)
                .mapToLong(conta -> saldos.getOrDefault(conta.id(), 0L)).sum();
    }

    private static Set<Long> idsDe(List<Conta> contas, Predicate<Conta> criterio) {
        return contas.stream().filter(criterio).map(Conta::id).collect(Collectors.toSet());
    }

    private static List<YearMonth> mesesEntre(YearMonth de, YearMonth ate) {
        List<YearMonth> meses = new ArrayList<>();
        for (YearMonth mes = de; !mes.isAfter(ate); mes = mes.plusMonths(1)) {
            meses.add(mes);
        }
        return meses;
    }

    private static YearMonth oMaisAntigo(YearMonth um, YearMonth outro) {
        return um.isBefore(outro) ? um : outro;
    }
}
