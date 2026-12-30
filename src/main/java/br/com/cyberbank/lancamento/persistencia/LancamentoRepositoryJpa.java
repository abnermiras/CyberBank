package br.com.cyberbank.lancamento.persistencia;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import br.com.cyberbank.lancamento.dominio.Cursor;
import br.com.cyberbank.lancamento.dominio.FiltroDeExtrato;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Pagina;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo;
import br.com.cyberbank.lancamento.dominio.DiaDeConta;
import br.com.cyberbank.lancamento.dominio.JanelaDoPrevisto;
import br.com.cyberbank.lancamento.dominio.SaldoDeConta;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.Situacao;
import br.com.cyberbank.lancamento.dominio.TotaisDeFatura;
import br.com.cyberbank.lancamento.dominio.TotalNoMes;
import br.com.cyberbank.lancamento.dominio.TotalPorSentido;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class LancamentoRepositoryJpa implements LancamentoRepository {

    private static final long NENHUM_ID = -1L;
    private static final List<Long> SEM_FILTRO = List.of(NENHUM_ID);
    private static final LocalDate DIA_QUALQUER = LocalDate.of(1970, 1, 1);

    private final LancamentoJpa jpa;

    LancamentoRepositoryJpa(LancamentoJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Lancamento salvar(Lancamento lancamento) {
        return paraDominio(jpa.save(paraEntidade(lancamento)));
    }

    @Override
    public List<Lancamento> salvarTodos(List<Lancamento> lancamentos) {
        return jpa.saveAll(lancamentos.stream().map(LancamentoRepositoryJpa::paraEntidade).toList())
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public Optional<Lancamento> buscarDoAmbiente(Long id, Long ambienteId) {
        return jpa.findByIdAndAmbienteId(id, ambienteId).map(LancamentoRepositoryJpa::paraDominio);
    }

    @Override
    public List<Lancamento> listarPorIds(Collection<Long> ids, Long ambienteId) {
        return ids.isEmpty()
                ? List.of()
                : jpa.findByIdInAndAmbienteId(ids, ambienteId).stream()
                        .map(LancamentoRepositoryJpa::paraDominio)
                        .toList();
    }

    @Override
    public Optional<Lancamento> buscarVisivel(Long id) {
        return jpa.findById(id).map(LancamentoRepositoryJpa::paraDominio);
    }

    @Override
    public List<Lancamento> listarDaTransferencia(Long transferenciaId, Long ambienteId) {
        return jpa.findByTransferenciaIdAndAmbienteIdOrderByIdAsc(transferenciaId, ambienteId)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<Lancamento> listarPrevistosVencidos(Long ambienteId, LocalDate ate) {
        return jpa.previstosVencidos(ambienteId, ate, Situacao.PREVISTO).stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public Pagina listarDoAmbiente(Long ambienteId, FiltroDeExtrato filtro, Cursor apos,
            int limite) {
        var pedido = PageRequest.of(0, limite + 1);

        boolean filtraCategoria = filtro.categorias() != null;
        boolean filtraPeriodo = filtro.periodo() != null;
        Collection<Long> categorias = filtraCategoria ? naoVazia(filtro.categorias()) : SEM_FILTRO;
        LocalDate de = filtraPeriodo ? filtro.periodo().de() : DIA_QUALQUER;
        LocalDate ate = filtraPeriodo ? filtro.periodo().ate() : DIA_QUALQUER;
        Collection<Long> faturas = filtraPeriodo ? naoVazia(filtro.periodo().faturas()) : SEM_FILTRO;

        List<LancamentoEntity> lidos = apos == null
                ? jpa.primeiraPagina(ambienteId, filtro.contaId(), filtro.somentePendentes(),
                        filtraCategoria, categorias, filtraPeriodo, de, ate, faturas, pedido)
                : jpa.paginaApos(ambienteId, filtro.contaId(), filtro.somentePendentes(),
                        filtraCategoria, categorias, filtraPeriodo, de, ate, faturas,
                        apos.dataEvento(), apos.id(), pedido);

        return Pagina.de(lidos.stream().map(LancamentoRepositoryJpa::paraDominio).toList(), limite);
    }

    @Override
    public List<Lancamento> listarDaFatura(Long faturaId) {
        return jpa.findByFaturaIdOrderByDataEventoAscIdAsc(faturaId)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<Lancamento> listarPagamentosDaFatura(Long faturaId) {
        return jpa.findByPagamentoDeFaturaIdOrderByDataEventoAscIdAsc(faturaId)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<Lancamento> listarDaContaPorEfeito(Long contaId, LocalDate de, LocalDate ate) {
        return jpa.findByContaIdAndDataEfeitoBetweenOrderByDataEfeitoAscIdAsc(contaId, de, ate)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public Map<Long, Long> faturaPagaPorTransferencia(Collection<Long> transferencias) {
        return transferencias.isEmpty()
                ? Map.of()
                : jpa.faturasPagas(transferencias).stream()
                        .collect(Collectors.toUnmodifiableMap(linha -> (Long) linha[0],
                                linha -> (Long) linha[1]));
    }

    @Override
    public Optional<Lancamento> buscarAberturaDaConta(Long contaId) {
        return jpa.findFirstByContaIdAndDoCicloTrueOrderByIdAsc(contaId)
                .map(LancamentoRepositoryJpa::paraDominio);
    }

    @Override
    public boolean contaTemLancamentoAntesDe(Long contaId, LocalDate dia) {
        return jpa.existsByContaIdAndDataEfeitoBefore(contaId, dia);
    }

    @Override
    public List<Lancamento> listarDoParcelamento(Long parcelamentoId, Long ambienteId) {
        return jpa.parcelasNaOrdemDasFaturas(parcelamentoId, ambienteId)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<Lancamento> listarDaRecorrencia(Long recorrenciaId, Long ambienteId) {
        return jpa.findByRecorrenciaIdAndAmbienteIdOrderByIdAsc(recorrenciaId, ambienteId)
                .stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public boolean temOcorrenciaNaFatura(Long recorrenciaId, Long faturaId) {
        return jpa.existsByRecorrenciaIdAndFaturaId(recorrenciaId, faturaId);
    }

    @Override
    public void excluirDoParcelamento(Long parcelamentoId, Long ambienteId) {
        jpa.deleteByParcelamentoIdAndAmbienteId(parcelamentoId, ambienteId);
    }

    @Override
    public Optional<Lancamento> buscarEstornoDe(Long lancamentoId, Long ambienteId) {
        return jpa.findByEstornoDeIdAndAmbienteId(lancamentoId, ambienteId)
                .map(LancamentoRepositoryJpa::paraDominio);
    }

    @Override
    public List<RelatorioDoPeriodo.BucketLido> somarPorCompetencia(Long ambienteId, LocalDate de,
            LocalDate ate, Collection<Long> faturas, Collection<Long> contas) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarPorCompetencia(ambienteId, de, ate, naoVazia(faturas), contas,
                        Situacao.PREVISTO).stream()
                .map(linha -> new RelatorioDoPeriodo.BucketLido(
                        (Long) linha[0],
                        YearMonth.of(((Number) linha[1]).intValue(), ((Number) linha[2]).intValue()),
                        new RelatorioDoMes.Bucket((Long) linha[3], (Sentido) linha[4],
                                ((Number) linha[5]).longValue(), ((Number) linha[6]).longValue())))
                .toList();
    }

    @Override
    public List<TotalNoMes> somarAportesPorMes(Long ambienteId, LocalDate de, LocalDate ate,
            Collection<Long> contas) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarAportesPorMes(ambienteId, de, ate, contas, Sentido.ENTRADA,
                        Situacao.PREVISTO).stream()
                .map(linha -> new TotalNoMes(
                        YearMonth.of(((Number) linha[0]).intValue(), ((Number) linha[1]).intValue()),
                        ((Number) linha[2]).longValue()))
                .toList();
    }

    @Override
    public List<Lancamento> maioresGastos(Long ambienteId, LocalDate de, LocalDate ate,
            Collection<Long> faturas, Collection<Long> contas,
            Collection<Long> categoriasDeSistema, int limite) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.maioresGastos(ambienteId, de, ate, naoVazia(faturas), contas,
                        naoVazia(categoriasDeSistema), Sentido.SAIDA, Situacao.PREVISTO,
                        PageRequest.of(0, limite)).stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public Optional<LocalDate> primeiraDataEfeito(Long ambienteId) {
        return Optional.ofNullable(jpa.primeiraDataEfeito(ambienteId));
    }

    private static Collection<Long> naoVazia(Collection<Long> ids) {
        return ids.isEmpty() ? List.of(NENHUM_ID) : ids;
    }

    @Override
    public List<TotalPorSentido> somarPrevistos(
            Long ambienteId, LocalDate de, LocalDate ate, Collection<Long> contas) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarPrevistos(ambienteId, de, ate, contas, Situacao.PREVISTO).stream()
                .map(linha -> new TotalPorSentido(
                        (Sentido) linha[0], ((Number) linha[1]).longValue()))
                .toList();
    }

    @Override
    public List<Lancamento> listarPrevistosAte(
            Long ambienteId, LocalDate de, LocalDate ate, Collection<Long> contas, int limite) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.previstosDoHorizonte(ambienteId, de, ate, contas, Situacao.PREVISTO,
                        PageRequest.of(0, limite)).stream()
                .map(LancamentoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<TotaisDeFatura> totaisDasFaturas(Collection<Long> faturaIds) {
        if (faturaIds.isEmpty()) {
            return List.of();
        }

        Map<Long, TotaisDeFatura> porFatura = new HashMap<>();
        for (Object[] linha : jpa.totaisDasFaturas(faturaIds.toArray(Long[]::new))) {
            Long faturaId = ((Number) linha[0]).longValue();
            porFatura.put(faturaId, new TotaisDeFatura(faturaId,
                    ((Number) linha[1]).longValue(), ((Number) linha[2]).longValue(),
                    ((Number) linha[3]).longValue(), ((Number) linha[4]).longValue(),
                    ((Number) linha[5]).longValue() > 0));
        }

        return faturaIds.stream()
                .map(faturaId -> porFatura.getOrDefault(faturaId,
                        new TotaisDeFatura(faturaId, 0, 0, 0, 0, false)))
                .toList();
    }

    @Override
    public long contarPendencias(Long ambienteId) {
        return jpa.countByAmbienteIdAndCategoriaIdIsNull(ambienteId);
    }

    @Override
    public long saldoRealizadoDaConta(Long contaId, LocalDate ate) {
        return jpa.somarRealizadoDaConta(contaId, ate, Sentido.ENTRADA, Situacao.PREVISTO);
    }

    @Override
    public List<SaldoDeConta> saldoRealizadoDasContas(Collection<Long> contas, LocalDate ate) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarRealizadoPorConta(contas, ate, Sentido.ENTRADA, Situacao.PREVISTO)
                .stream()
                .map(linha -> new SaldoDeConta((Long) linha[0], ((Number) linha[1]).longValue()))
                .toList();
    }

    @Override
    public List<SaldoDeConta> saldoRealizadoDoAmbienteNasContas(Long ambienteId,
            Collection<Long> contas, LocalDate ate) {
        if (contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarRealizadoDoAmbientePorConta(ambienteId, contas, ate, Sentido.ENTRADA,
                        Situacao.PREVISTO)
                .stream()
                .map(linha -> new SaldoDeConta((Long) linha[0], ((Number) linha[1]).longValue()))
                .toList();
    }

    @Override
    public List<SaldoDeConta> previstoDoAmbienteNasContas(Long ambienteId,
            Collection<Long> contas, JanelaDoPrevisto janela) {
        if (janela.vazia() || contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarPrevistoDoAmbientePorConta(ambienteId, contas, janela.de(), janela.ate(),
                        Sentido.ENTRADA, Situacao.PREVISTO)
                .stream()
                .map(linha -> new SaldoDeConta((Long) linha[0], ((Number) linha[1]).longValue()))
                .toList();
    }

    @Override
    public long saldoDoContratoDeCartao(Long contaId, LocalDate ate) {
        return jpa.saldoDoContratoDeCartao(contaId, ate);
    }

    @Override
    public List<SaldoDeConta> previstoDasContas(Collection<Long> contas, JanelaDoPrevisto janela) {
        if (janela.vazia() || contas.isEmpty()) {
            return List.of();
        }
        return jpa.somarPrevistoPorConta(contas, janela.de(), janela.ate(),
                        Sentido.ENTRADA, Situacao.PREVISTO)
                .stream()
                .map(linha -> new SaldoDeConta((Long) linha[0], ((Number) linha[1]).longValue()))
                .toList();
    }

    @Override
    public List<DiaDeConta> ultimoValorInformadoPorConta(Long ambienteId,
            Collection<Long> categorias) {
        if (categorias.isEmpty()) {
            return List.of();
        }
        return jpa.ultimoDiaPorConta(ambienteId, categorias).stream()
                .map(linha -> new DiaDeConta((Long) linha[0], (LocalDate) linha[1]))
                .toList();
    }

    @Override
    public boolean contaTemLancamento(Long contaId) {
        return jpa.existsByContaId(contaId);
    }

    @Override
    public boolean meioTemLancamento(Long meioId) {
        return jpa.existsByMeioId(meioId);
    }

    @Override
    public boolean categoriaTemLancamento(Long categoriaId) {
        return jpa.existsByCategoriaId(categoriaId);
    }

    @Override
    public boolean temEstorno(Long lancamentoId) {
        return jpa.existsByEstornoDeId(lancamentoId);
    }

    @Override
    public void excluir(Long id, Long ambienteId) {
        jpa.deleteByIdAndAmbienteId(id, ambienteId);
    }

    @Override
    public void excluirPrevistosDaConta(Long contaId, Long ambienteId) {
        jpa.apagarPrevistosDaConta(contaId, ambienteId, Situacao.PREVISTO);
    }

    @Override
    public long proximoIdDeTransferencia() {
        return jpa.proximoIdDeTransferencia();
    }

    @Override
    public long proximoIdDeRolagem() {
        return jpa.proximoIdDeRolagem();
    }

    @Override
    public int liquidarProvisionadosDaFatura(Long faturaId) {
        return jpa.liquidarProvisionadosDaFatura(faturaId);
    }

    private static LancamentoEntity paraEntidade(Lancamento l) {
        return new LancamentoEntity(l.id(), l.ambienteId(), l.contaId(), l.meioId(),
                l.categoriaId(), l.autorId(), l.sentido(), l.valorCentavos(), l.dataEvento(),
                l.dataEfeito(), l.descricao(), l.situacao(), l.transferenciaId(), l.estornoDeId(),
                l.faturaId(), l.pagamentoDeFaturaId(), l.rolagemDeFatura(), l.parcelamentoId(),
                l.recorrenciaId(),
                l.doCiclo(), l.estabelecimento(), l.criadoEm());
    }

    private static Lancamento paraDominio(LancamentoEntity e) {
        return new Lancamento(e.getId(), e.getAmbienteId(), e.getContaId(), e.getMeioId(),
                e.getCategoriaId(), e.getAutorId(), e.getSentido(), e.getValorCentavos(),
                e.getDataEvento(), e.getDataEfeito(), e.getDescricao(), e.getSituacao(),
                e.getTransferenciaId(), e.getEstornoDeId(), e.getFaturaId(),
                e.getPagamentoDeFaturaId(), e.getRolagemDeFatura(), e.getParcelamentoId(),
                e.getRecorrenciaId(), e.isDoCiclo(), e.getEstabelecimento(), e.getCriadoEm());
    }
}
