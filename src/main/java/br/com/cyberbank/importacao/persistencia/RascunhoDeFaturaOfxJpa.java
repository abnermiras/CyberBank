package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RascunhoDeFaturaOfxJpa extends JpaRepository<RascunhoDeFaturaOfxEntity, Long> {

    List<RascunhoDeFaturaOfxEntity> findByAmbienteIdAndChaveIn(Long ambienteId,
            Collection<String> chaves);

    Optional<RascunhoDeFaturaOfxEntity> findByAmbienteIdAndChave(Long ambienteId, String chave);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from RascunhoDeFaturaOfxEntity r
             where r.ambienteId = :ambienteId and r.chave in :chaves
            """)
    int apagar(@Param("ambienteId") Long ambienteId, @Param("chaves") Collection<String> chaves);
}
