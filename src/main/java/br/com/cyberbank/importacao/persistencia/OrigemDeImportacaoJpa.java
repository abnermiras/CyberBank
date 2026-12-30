package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;

import br.com.cyberbank.importacao.dominio.OrigemDeImportacao;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OrigemDeImportacaoJpa extends JpaRepository<OrigemDeImportacaoEntity, Long> {

    @Query("""
            select o.linha from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.fonte = :fonte and o.documento = :documento
            """)
    List<Short> linhas(@Param("ambienteId") Long ambienteId,
            @Param("fonte") TipoDeDocumento fonte, @Param("documento") String documento);

    @Query("""
            select o.documento from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.fonte = :fonte and o.documento in :documentos
               and o.ignorada = false
            """)
    List<String> documentos(@Param("ambienteId") Long ambienteId,
            @Param("fonte") TipoDeDocumento fonte,
            @Param("documentos") Collection<String> documentos);

    @Query("""
            select new br.com.cyberbank.importacao.dominio.OrigemDeImportacao(
                   o.ambienteId, o.fonte, o.documento, cast(o.linha as integer), o.lancamentoId,
                   o.casada)
              from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.fonte = :fonte and o.documento in :documentos
               and o.ignorada = false
            """)
    List<OrigemDeImportacao> lancadas(@Param("ambienteId") Long ambienteId,
            @Param("fonte") TipoDeDocumento fonte,
            @Param("documentos") Collection<String> documentos);

    @Query("""
            select o.lancamentoId from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.compra = :compra
            """)
    List<Long> lancamentosDaCompra(@Param("ambienteId") Long ambienteId,
            @Param("compra") String compra);

    @Query("""
            select o.lancamentoId from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.lancamentoId in :lancamentos
            """)
    List<Long> comOrigem(@Param("ambienteId") Long ambienteId,
            @Param("lancamentos") Collection<Long> lancamentos);

    @Query("""
            select new br.com.cyberbank.importacao.dominio.OrigemDeImportacao(
                   o.ambienteId, o.fonte, o.documento, cast(o.linha as integer), o.lancamentoId)
              from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.lancamentoId in :lancamentos
            """)
    List<OrigemDeImportacao> dosLancamentos(@Param("ambienteId") Long ambienteId,
            @Param("lancamentos") Collection<Long> lancamentos);

    @Query("""
            select o.documento from OrigemDeImportacaoEntity o
             where o.ambienteId = :ambienteId and o.fonte = :fonte and o.documento in :documentos
               and o.ignorada = true
            """)
    List<String> ignorados(@Param("ambienteId") Long ambienteId,
            @Param("fonte") TipoDeDocumento fonte,
            @Param("documentos") Collection<String> documentos);
}
