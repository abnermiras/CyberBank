package br.com.cyberbank.lancamento.persistencia;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.Situacao;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LancamentoJpa extends JpaRepository<LancamentoEntity, Long> {

    Optional<LancamentoEntity> findByIdAndAmbienteId(Long id, Long ambienteId);

    List<LancamentoEntity> findByIdInAndAmbienteId(Collection<Long> ids, Long ambienteId);

    List<LancamentoEntity> findByTransferenciaIdAndAmbienteIdOrderByIdAsc(
            Long transferenciaId, Long ambienteId);

    List<LancamentoEntity> findByFaturaIdOrderByDataEventoAscIdAsc(Long faturaId);

    List<LancamentoEntity> findByPagamentoDeFaturaIdOrderByDataEventoAscIdAsc(Long faturaId);

    List<LancamentoEntity> findByContaIdAndDataEfeitoBetweenOrderByDataEfeitoAscIdAsc(
            Long contaId, LocalDate de, LocalDate ate);

    @Query("""
            select l.transferenciaId, l.pagamentoDeFaturaId from LancamentoEntity l
             where l.transferenciaId in :transferencias and l.pagamentoDeFaturaId is not null
            """)
    List<Object[]> faturasPagas(@Param("transferencias") Collection<Long> transferencias);

    Optional<LancamentoEntity> findFirstByContaIdAndDoCicloTrueOrderByIdAsc(Long contaId);

    boolean existsByContaIdAndDataEfeitoBefore(Long contaId, LocalDate dia);

    List<LancamentoEntity> findByRecorrenciaIdAndAmbienteIdOrderByIdAsc(Long recorrenciaId,
            Long ambienteId);

    boolean existsByRecorrenciaIdAndFaturaId(Long recorrenciaId, Long faturaId);

    @Query(value = """
            SELECT l.* FROM lancamento l
            LEFT JOIN fatura f ON f.id = l.fatura_id
            WHERE l.parcelamento_id = :parcelamentoId AND l.ambiente_id = :ambienteId
            ORDER BY f.data_vencimento NULLS LAST, l.id
            """, nativeQuery = true)
    List<LancamentoEntity> parcelasNaOrdemDasFaturas(@Param("parcelamentoId") Long parcelamentoId,
            @Param("ambienteId") Long ambienteId);

    void deleteByParcelamentoIdAndAmbienteId(Long parcelamentoId, Long ambienteId);

    boolean existsByContaId(Long contaId);

    boolean existsByMeioId(Long meioId);

    boolean existsByCategoriaId(Long categoriaId);

    boolean existsByEstornoDeId(Long estornoDeId);

    Optional<LancamentoEntity> findByEstornoDeIdAndAmbienteId(Long estornoDeId, Long ambienteId);

    void deleteByIdAndAmbienteId(Long id, Long ambienteId);

    @Modifying
    @Query("""
            delete from LancamentoEntity l
             where l.contaId = :contaId and l.ambienteId = :ambienteId
               and l.situacao = :previsto
            """)
    void apagarPrevistosDaConta(@Param("contaId") Long contaId,
            @Param("ambienteId") Long ambienteId,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l from LancamentoEntity l
             where ((:contaId is null and l.ambienteId = :ambienteId)
                    or (:contaId is not null and l.contaId = :contaId
                        and (:somentePendentes = false or l.ambienteId = :ambienteId)))
               and (:somentePendentes = false or l.categoriaId is null)
               and (:filtraCategoria = false or l.categoriaId in :categorias)
               and (:filtraPeriodo = false
                    or (l.faturaId is null and l.dataEfeito between :de and :ate)
                    or l.faturaId in :faturas)
             order by l.dataEvento desc, l.id desc
            """)
    List<LancamentoEntity> primeiraPagina(@Param("ambienteId") Long ambienteId,
            @Param("contaId") Long contaId,
            @Param("somentePendentes") boolean somentePendentes,
            @Param("filtraCategoria") boolean filtraCategoria,
            @Param("categorias") Collection<Long> categorias,
            @Param("filtraPeriodo") boolean filtraPeriodo,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("faturas") Collection<Long> faturas,
            Pageable pagina);

    @Query("""
            select l from LancamentoEntity l
             where ((:contaId is null and l.ambienteId = :ambienteId)
                    or (:contaId is not null and l.contaId = :contaId
                        and (:somentePendentes = false or l.ambienteId = :ambienteId)))
               and (:somentePendentes = false or l.categoriaId is null)
               and (:filtraCategoria = false or l.categoriaId in :categorias)
               and (:filtraPeriodo = false
                    or (l.faturaId is null and l.dataEfeito between :de and :ate)
                    or l.faturaId in :faturas)
               and (l.dataEvento < :dataEvento
                    or (l.dataEvento = :dataEvento and l.id < :id))
             order by l.dataEvento desc, l.id desc
            """)
    List<LancamentoEntity> paginaApos(@Param("ambienteId") Long ambienteId,
            @Param("contaId") Long contaId,
            @Param("somentePendentes") boolean somentePendentes,
            @Param("filtraCategoria") boolean filtraCategoria,
            @Param("categorias") Collection<Long> categorias,
            @Param("filtraPeriodo") boolean filtraPeriodo,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("faturas") Collection<Long> faturas,
            @Param("dataEvento") LocalDate dataEvento,
            @Param("id") Long id,
            Pageable pagina);

    @Query("""
            select coalesce(sum(case when l.sentido = :entrada
                                     then l.valorCentavos else -l.valorCentavos end), 0)
              from LancamentoEntity l
             where l.contaId = :contaId
               and l.situacao <> :previsto
               and l.dataEfeito <= :ate
            """)
    long somarRealizadoDaConta(@Param("contaId") Long contaId,
            @Param("ate") LocalDate ate,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l.contaId, coalesce(sum(case when l.sentido = :entrada
                                                then l.valorCentavos else -l.valorCentavos end), 0)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.contaId in :contas
               and l.situacao <> :previsto
               and l.dataEfeito <= :ate
             group by l.contaId
            """)
    List<Object[]> somarRealizadoDoAmbientePorConta(@Param("ambienteId") Long ambienteId,
            @Param("contas") Collection<Long> contas,
            @Param("ate") LocalDate ate,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l.contaId, coalesce(sum(case when l.sentido = :entrada
                                                then l.valorCentavos else -l.valorCentavos end), 0)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.contaId in :contas
               and l.situacao = :previsto
               and l.dataEfeito between :de and :ate
             group by l.contaId
            """)
    List<Object[]> somarPrevistoDoAmbientePorConta(@Param("ambienteId") Long ambienteId,
            @Param("contas") Collection<Long> contas,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query(value = """
            select fatura_id, total_centavos, pago_centavos, rolado_centavos, agendado_centavos,
                   provisionados
              from totais_das_faturas(cast(:faturas as bigint[]))
            """, nativeQuery = true)
    List<Object[]> totaisDasFaturas(@Param("faturas") Long[] faturas);

    @Query(value = "select saldo_do_contrato_de_cartao(:contaId, :ate)", nativeQuery = true)
    long saldoDoContratoDeCartao(@Param("contaId") Long contaId, @Param("ate") LocalDate ate);

    @Query(value = "select liquidar_provisionados_da_fatura(:faturaId)", nativeQuery = true)
    int liquidarProvisionadosDaFatura(@Param("faturaId") Long faturaId);

    @Query("""
            select l.contaId, coalesce(sum(case when l.sentido = :entrada
                                                then l.valorCentavos else -l.valorCentavos end), 0)
              from LancamentoEntity l
             where l.contaId in :contas
               and l.situacao <> :previsto
               and l.dataEfeito <= :ate
             group by l.contaId
            """)
    List<Object[]> somarRealizadoPorConta(@Param("contas") Collection<Long> contas,
            @Param("ate") LocalDate ate,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao = :previsto
               and l.dataEfeito <= :ate
             order by l.dataEfeito asc, l.id asc
            """)
    List<LancamentoEntity> previstosVencidos(@Param("ambienteId") Long ambienteId,
            @Param("ate") LocalDate ate,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l.faturaId, year(l.dataEfeito), month(l.dataEfeito),
                   l.categoriaId, l.sentido, sum(l.valorCentavos), count(l)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao <> :previsto
               and l.contaId in :contas
               and ((l.faturaId is null and l.dataEfeito between :de and :ate)
                    or l.faturaId in :faturas)
             group by l.faturaId, year(l.dataEfeito), month(l.dataEfeito),
                      l.categoriaId, l.sentido
            """)
    List<Object[]> somarPorCompetencia(@Param("ambienteId") Long ambienteId,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("faturas") Collection<Long> faturas,
            @Param("contas") Collection<Long> contas,
            @Param("previsto") Situacao previsto);

    @Query("""
            select year(l.dataEfeito), month(l.dataEfeito), coalesce(sum(l.valorCentavos), 0)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao <> :previsto
               and l.sentido = :entrada
               and l.transferenciaId is not null
               and l.dataEfeito between :de and :ate
               and l.contaId in :contas
             group by year(l.dataEfeito), month(l.dataEfeito)
            """)
    List<Object[]> somarAportesPorMes(@Param("ambienteId") Long ambienteId,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("contas") Collection<Long> contas,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao <> :previsto
               and l.sentido = :saida
               and l.contaId in :contas
               and (l.categoriaId is null or l.categoriaId not in :sistema)
               and ((l.faturaId is null and l.dataEfeito between :de and :ate)
                    or l.faturaId in :faturas)
             order by l.valorCentavos desc, l.dataEvento desc, l.id desc
            """)
    List<LancamentoEntity> maioresGastos(@Param("ambienteId") Long ambienteId,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("faturas") Collection<Long> faturas,
            @Param("contas") Collection<Long> contas,
            @Param("sistema") Collection<Long> sistema,
            @Param("saida") Sentido saida,
            @Param("previsto") Situacao previsto,
            Pageable pagina);

    @Query("""
            select min(l.dataEfeito) from LancamentoEntity l where l.ambienteId = :ambienteId
            """)
    LocalDate primeiraDataEfeito(@Param("ambienteId") Long ambienteId);

    @Query("""
            select l.contaId, max(l.dataEvento)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.categoriaId in :categorias
             group by l.contaId
            """)
    List<Object[]> ultimoDiaPorConta(@Param("ambienteId") Long ambienteId,
            @Param("categorias") Collection<Long> categorias);

    @Query("""
            select l.contaId, coalesce(sum(case when l.sentido = :entrada
                                                then l.valorCentavos else -l.valorCentavos end), 0)
              from LancamentoEntity l
             where l.contaId in :contas
               and l.situacao = :previsto
               and l.dataEfeito between :de and :ate
             group by l.contaId
            """)
    List<Object[]> somarPrevistoPorConta(@Param("contas") Collection<Long> contas,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("entrada") Sentido entrada,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l.sentido, coalesce(sum(l.valorCentavos), 0)
              from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao = :previsto
               and l.dataEfeito between :de and :ate
               and l.contaId in :contas
             group by l.sentido
            """)
    List<Object[]> somarPrevistos(@Param("ambienteId") Long ambienteId,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("contas") Collection<Long> contas,
            @Param("previsto") Situacao previsto);

    @Query("""
            select l from LancamentoEntity l
             where l.ambienteId = :ambienteId
               and l.situacao = :previsto
               and l.dataEfeito between :de and :ate
               and l.contaId in :contas
             order by l.dataEfeito asc, l.id asc
            """)
    List<LancamentoEntity> previstosDoHorizonte(@Param("ambienteId") Long ambienteId,
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate,
            @Param("contas") Collection<Long> contas,
            @Param("previsto") Situacao previsto,
            Pageable pagina);

    long countByAmbienteIdAndCategoriaIdIsNull(Long ambienteId);

    @Query(value = "select nextval('transferencia_id_seq')", nativeQuery = true)
    long proximoIdDeTransferencia();

    @Query(value = "select nextval('rolagem_de_fatura_seq')", nativeQuery = true)
    long proximoIdDeRolagem();
}
