package br.com.cyberbank.lancamento.dominio;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface LancamentoRepository {

    Lancamento salvar(Lancamento lancamento);

    List<Lancamento> salvarTodos(List<Lancamento> lancamentos);

    Optional<Lancamento> buscarDoAmbiente(Long id, Long ambienteId);

    List<Lancamento> listarPorIds(Collection<Long> ids, Long ambienteId);

    Optional<Lancamento> buscarVisivel(Long id);

    List<Lancamento> listarDaTransferencia(Long transferenciaId, Long ambienteId);

    List<Lancamento> listarDaFatura(Long faturaId);

    List<Lancamento> listarPagamentosDaFatura(Long faturaId);

    List<Lancamento> listarDaContaPorEfeito(Long contaId, LocalDate de, LocalDate ate);

    Map<Long, Long> faturaPagaPorTransferencia(Collection<Long> transferencias);

    Optional<Lancamento> buscarAberturaDaConta(Long contaId);

    boolean contaTemLancamentoAntesDe(Long contaId, LocalDate dia);

    List<Lancamento> listarDoParcelamento(Long parcelamentoId, Long ambienteId);

    List<Lancamento> listarDaRecorrencia(Long recorrenciaId, Long ambienteId);

    boolean temOcorrenciaNaFatura(Long recorrenciaId, Long faturaId);

    void excluirDoParcelamento(Long parcelamentoId, Long ambienteId);

    Optional<Lancamento> buscarEstornoDe(Long lancamentoId, Long ambienteId);

    List<Lancamento> listarPrevistosVencidos(Long ambienteId, LocalDate ate);

    Pagina listarDoAmbiente(Long ambienteId, FiltroDeExtrato filtro, Cursor apos, int limite);

    List<RelatorioDoPeriodo.BucketLido> somarPorCompetencia(Long ambienteId, LocalDate de,
            LocalDate ate, Collection<Long> faturas, Collection<Long> contas);

    List<TotalNoMes> somarAportesPorMes(Long ambienteId, LocalDate de, LocalDate ate,
            Collection<Long> contas);

    List<Lancamento> maioresGastos(Long ambienteId, LocalDate de, LocalDate ate,
            Collection<Long> faturas, Collection<Long> contas,
            Collection<Long> categoriasDeSistema, int limite);

    Optional<LocalDate> primeiraDataEfeito(Long ambienteId);

    List<TotalPorSentido> somarPrevistos(
            Long ambienteId, LocalDate de, LocalDate ate, Collection<Long> contas);

    List<Lancamento> listarPrevistosAte(
            Long ambienteId, LocalDate de, LocalDate ate, Collection<Long> contas, int limite);

    List<TotaisDeFatura> totaisDasFaturas(Collection<Long> faturaIds);

    long contarPendencias(Long ambienteId);

    long saldoRealizadoDaConta(Long contaId, LocalDate ate);

    List<SaldoDeConta> saldoRealizadoDasContas(Collection<Long> contas, LocalDate ate);

    List<SaldoDeConta> previstoDasContas(Collection<Long> contas, JanelaDoPrevisto janela);

    List<SaldoDeConta> saldoRealizadoDoAmbienteNasContas(Long ambienteId, Collection<Long> contas,
            LocalDate ate);

    List<SaldoDeConta> previstoDoAmbienteNasContas(Long ambienteId, Collection<Long> contas,
            JanelaDoPrevisto janela);

    long saldoDoContratoDeCartao(Long contaId, LocalDate ate);

    List<DiaDeConta> ultimoValorInformadoPorConta(Long ambienteId, Collection<Long> categorias);

    boolean contaTemLancamento(Long contaId);

    boolean meioTemLancamento(Long meioId);

    boolean categoriaTemLancamento(Long categoriaId);

    boolean temEstorno(Long lancamentoId);

    void excluir(Long id, Long ambienteId);

    void excluirPrevistosDaConta(Long contaId, Long ambienteId);

    long proximoIdDeTransferencia();

    long proximoIdDeRolagem();

    int liquidarProvisionadosDaFatura(Long faturaId);
}
