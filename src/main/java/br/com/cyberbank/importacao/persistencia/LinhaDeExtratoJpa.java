package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LinhaDeExtratoJpa extends JpaRepository<LinhaDeExtratoEntity, Long> {

    @Query("""
            select l.chave from LinhaDeExtratoEntity l
             where l.ambienteId = :ambienteId and l.chave in :chaves and l.ignorada = true
            """)
    List<String> ignoradas(@Param("ambienteId") Long ambienteId,
            @Param("chaves") Collection<String> chaves);

    @Query("""
            select l.chave from LinhaDeExtratoEntity l
             where l.ambienteId = :ambienteId and l.chave in :chaves and l.ignorada = false
               and exists (select 1 from LinhaDeExtratoLancamentoEntity v where v.linhaId = l.id)
            """)
    List<String> comLancamento(@Param("ambienteId") Long ambienteId,
            @Param("chaves") Collection<String> chaves);

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from LinhaDeExtratoEntity l
             where l.ambienteId = :ambienteId and l.chave = :chave and l.ignorada = false
               and not exists (select 1 from LinhaDeExtratoLancamentoEntity v
                                where v.linhaId = l.id)
            """)
    int apagarSemLancamento(@Param("ambienteId") Long ambienteId, @Param("chave") String chave);
}
