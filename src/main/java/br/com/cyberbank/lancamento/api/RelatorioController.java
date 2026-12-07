package br.com.cyberbank.lancamento.api;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.fatura.aplicacao.FaturaNaHome;
import br.com.cyberbank.fatura.aplicacao.VerFaturasQueImportamUseCase;
import br.com.cyberbank.lancamento.aplicacao.MontarPainelUseCase;
import br.com.cyberbank.lancamento.aplicacao.Painel;
import br.com.cyberbank.lancamento.aplicacao.ResumirMesUseCase;
import br.com.cyberbank.lancamento.dominio.ComparacaoComAMedia;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo;
import br.com.cyberbank.lancamento.dominio.ResumoDoMes;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/relatorios")
public class RelatorioController {

    public record GastoResponse(Long categoriaId, String nome, String cor,
                                long totalCentavos, long lancamentos) {
    }

    public record PrevistoResponse(Long id, LocalDate dataEfeito, String descricao, String sentido,
                                   long valorCentavos, Long contaId, Long categoriaId) {
    }

    public record ResumoResponse(String mes, LocalDate primeiroDia, LocalDate ultimoDia,
                                 LocalDate hoje, int diasAteOFimDoMes,
                                 long emCaixaCentavos, long guardadoCentavos,
                                 long patrimonioCentavos, long sobraAteOFimDoMesCentavos,
                                 long aPagarCentavos, long aReceberCentavos,
                                 long faturasAPagarCentavos,
                                 long entrouNoMesCentavos, long saiuNoMesCentavos,
                                 long guardadoNoMesCentavos, long pendencias,
                                 List<GastoResponse> gastoPorCategoria,
                                 List<PrevistoResponse> proximos,
                                 List<FaturaResponse> faturas) {
    }

    public record FaturaResponse(Long cartaoId, String cartao, Long faturaId, String competencia,
                                 String status, LocalDate dataFechamento,
                                 LocalDate dataVencimento, long totalCentavos,
                                 long aPagarCentavos, long agendadoCentavos,
                                 long dividaCentavos, boolean recebePagamento) {
    }

    public record PainelResponse(String de, String ate, String foco, LocalDate hoje,
                                 TotaisResponse totais, List<MesResponse> meses,
                                 List<CategoriaNoPeriodoResponse> categorias,
                                 ComparacaoResponse comparacao, List<MaiorGastoResponse> maiores) {
    }

    public record TotaisResponse(long entrouCentavos, long saiuCentavos, long guardouCentavos,
                                 long sobrouCentavos, Long patrimonioNoInicioCentavos,
                                 Long patrimonioNoFimCentavos, Long patrimonioVariacaoCentavos) {
    }

    public record MesResponse(String mes, boolean emCurso, long entrouCentavos,
                              long saiuCentavos, long guardouCentavos, long sobrouCentavos,
                              Long emCaixaNoFimCentavos, Long guardadoNoFimCentavos,
                              Long patrimonioNoFimCentavos) {
    }

    public record CategoriaNoPeriodoResponse(Long categoriaId, String nome, String cor,
                                             long totalCentavos, long lancamentos,
                                             List<Long> porMes,
                                             List<CategoriaNoPeriodoResponse> filhas) {
    }

    public record ComparacaoResponse(String foco, int mesesNaMedia, boolean compara,
                                     List<LinhaDaComparacaoResponse> linhas) {
    }

    public record LinhaDaComparacaoResponse(Long categoriaId, String nome, String cor,
                                            long noMesCentavos, long mediaCentavos,
                                            long diferencaCentavos, Integer diferencaPercentual) {
    }

    public record MaiorGastoResponse(Long id, LocalDate dataEvento, String descricao, Long contaId,
                                     Long categoriaId, long valorCentavos, String competencia) {
    }

    private final ResumirMesUseCase resumirMes;
    private final MontarPainelUseCase montarPainel;
    private final VerFaturasQueImportamUseCase verFaturasQueImportam;
    private final DiaLocal diaLocal;

    public RelatorioController(ResumirMesUseCase resumirMes, MontarPainelUseCase montarPainel,
            VerFaturasQueImportamUseCase verFaturasQueImportam, DiaLocal diaLocal) {
        this.resumirMes = resumirMes;
        this.montarPainel = montarPainel;
        this.verFaturasQueImportam = verFaturasQueImportam;
        this.diaLocal = diaLocal;
    }

    @GetMapping("/painel")
    public PainelResponse painel(@RequestParam(required = false) String de,
            @RequestParam(required = false) String ate,
            @RequestParam(required = false) String foco) {

        List<ErroDeValidacao> erros = new ArrayList<>();
        YearMonth ateLido = lerMes("ate", ate, montarPainel.mesCorrente(), erros);
        YearMonth deLido = lerMes("de", de,
                ateLido == null ? null
                        : ateLido.minusMonths(MontarPainelUseCase.MESES_POR_PADRAO - 1), erros);
        YearMonth focoLido = lerMes("foco", foco, null, erros);
        if (focoLido == null && deLido != null && ateLido != null && foco == null) {
            focoLido = montarPainel.focoPadrao(deLido, ateLido);
        }

        if (erros.isEmpty()) {
            if (deLido.isAfter(ateLido)) {
                erros.add(new ErroDeValidacao("ate", "ANTERIOR", "O fim vem depois do início."));
            } else if (deLido.plusMonths(MontarPainelUseCase.PERIODO_MAXIMO_EM_MESES)
                    .isBefore(ateLido.plusMonths(1))) {
                erros.add(new ErroDeValidacao("de", "FORA_DA_FAIXA",
                        "O período tem no máximo "
                                + MontarPainelUseCase.PERIODO_MAXIMO_EM_MESES + " meses."));
            } else if (focoLido.isBefore(deLido) || focoLido.isAfter(ateLido)) {
                erros.add(new ErroDeValidacao("foco", "FORA_DA_FAIXA",
                        "O mês em foco precisa estar no período."));
            }
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }

        Painel painel = montarPainel.executar(ContextoDaRequisicao.ambienteId(), deLido, ateLido,
                focoLido);

        return new PainelResponse(
                painel.de().toString(), painel.ate().toString(), painel.foco().toString(),
                painel.hoje(),
                new TotaisResponse(painel.entrouCentavos(), painel.saiuCentavos(),
                        painel.guardouCentavos(), painel.sobrouCentavos(),
                        painel.patrimonioNoInicioCentavos(), painel.patrimonioNoFimCentavos(),
                        painel.patrimonioVariacaoCentavos()),
                painel.meses().stream().map(RelatorioController::mes).toList(),
                painel.categorias().stream().map(RelatorioController::categoriaNoPeriodo).toList(),
                comparacao(painel.comparacao()),
                painel.maiores().stream().map(RelatorioController::maiorGasto).toList());
    }

    private static YearMonth lerMes(String campo, String valor, YearMonth padrao,
            List<ErroDeValidacao> erros) {
        if (valor == null || valor.isBlank()) {
            return padrao;
        }
        try {
            return YearMonth.parse(valor);
        } catch (DateTimeParseException e) {
            erros.add(new ErroDeValidacao(campo, "FORMATO", "Use AAAA-MM."));
            return null;
        }
    }

    private static MesResponse mes(Painel.MesDoPainel mes) {
        return new MesResponse(mes.mes().toString(), mes.emCurso(), mes.entrouCentavos(),
                mes.saiuCentavos(), mes.guardouCentavos(), mes.sobrouCentavos(),
                mes.emCaixaNoFimCentavos(), mes.guardadoNoFimCentavos(),
                mes.patrimonioNoFimCentavos());
    }

    private static CategoriaNoPeriodoResponse categoriaNoPeriodo(
            RelatorioDoPeriodo.LinhaDeCategoria linha) {
        return new CategoriaNoPeriodoResponse(linha.categoriaId(), linha.nome(), linha.cor(),
                linha.totalCentavos(), linha.lancamentos(), linha.porMes(),
                linha.filhas().stream().map(RelatorioController::categoriaNoPeriodo).toList());
    }

    private static ComparacaoResponse comparacao(ComparacaoComAMedia.Resultado resultado) {
        return new ComparacaoResponse(resultado.foco().toString(), resultado.mesesNaMedia(),
                resultado.compara(),
                resultado.linhas().stream()
                        .map(linha -> new LinhaDaComparacaoResponse(linha.categoriaId(),
                                linha.nome(), linha.cor(), linha.noMesCentavos(),
                                linha.mediaCentavos(), linha.diferencaCentavos(),
                                linha.diferencaPercentual()))
                        .toList());
    }

    private static MaiorGastoResponse maiorGasto(Painel.GastoNoMes gasto) {
        Lancamento lancamento = gasto.lancamento();
        return new MaiorGastoResponse(lancamento.id(), lancamento.dataEvento(),
                lancamento.descricao(), lancamento.contaId(), lancamento.categoriaId(),
                lancamento.valorCentavos(), gasto.competencia().toString());
    }

    @GetMapping("/resumo")
    public ResumoResponse resumo(@RequestParam(required = false) String mes) {
        YearMonth escolhido = mesEscolhido(mes);
        ResumoDoMes resumo = resumirMes.executar(ContextoDaRequisicao.ambienteId(), escolhido);

        return new ResumoResponse(
                escolhido.toString(),
                resumo.primeiroDia(),
                resumo.ultimoDia(),
                resumo.hoje(),
                resumo.diasAteOFimDoMes(),
                resumo.emCaixaCentavos(),
                resumo.guardadoCentavos(),
                resumo.patrimonioCentavos(),
                resumo.sobraAteOFimDoMesCentavos(),
                resumo.aPagarCentavos(),
                resumo.aReceberCentavos(),
                resumo.faturasAPagarCentavos(),
                resumo.entrouNoMesCentavos(),
                resumo.saiuNoMesCentavos(),
                resumo.guardadoNoMesCentavos(),
                resumo.pendencias(),
                resumo.gastoPorCategoria().stream().map(RelatorioController::gasto).toList(),
                resumo.proximos().stream().map(RelatorioController::previsto).toList(),
                verFaturasQueImportam.executar(ContextoDaRequisicao.ambienteId()).stream()
                        .map(RelatorioController::fatura).toList());
    }

    private static FaturaResponse fatura(FaturaNaHome naHome) {
        var fatura = naHome.fatura().fatura();
        var numeros = naHome.fatura().numeros();

        return new FaturaResponse(naHome.cartao().id(), naHome.cartao().nome(), fatura.id(),
                fatura.competencia().toString(), fatura.status().name(), fatura.dataFechamento(),
                fatura.dataVencimento(), numeros.totalCentavos(), numeros.aPagarCentavos(),
                numeros.agendadoCentavos(), naHome.dividaCentavos(),
                fatura.naJanelaDoPagamentoEDaAbertura(numeros));
    }

    private YearMonth mesEscolhido(String mes) {
        if (mes == null || mes.isBlank()) {
            return YearMonth.from(diaLocal.hoje());
        }
        try {
            return YearMonth.parse(mes);
        } catch (DateTimeParseException e) {
            throw new ValidacaoException(List.of(
                    new ErroDeValidacao("mes", "FORMATO", "Use AAAA-MM.")));
        }
    }

    private static GastoResponse gasto(RelatorioDoMes.GastoDeCategoria linha) {
        return new GastoResponse(linha.categoriaId(), linha.nome(), linha.cor(),
                linha.totalCentavos(), linha.lancamentos());
    }

    private static PrevistoResponse previsto(Lancamento lancamento) {
        return new PrevistoResponse(lancamento.id(), lancamento.dataEfeito(),
                lancamento.descricao(), lancamento.sentido().name(),
                lancamento.valorCentavos(), lancamento.contaId(), lancamento.categoriaId());
    }
}
