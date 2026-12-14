package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RascunhoDeExtratoJpa extends JpaRepository<RascunhoDeExtratoEntity, Long> {

    List<RascunhoDeExtratoEntity> findByAmbienteIdAndChaveIn(Long ambienteId,
            Collection<String> chaves);

    Optional<RascunhoDeExtratoEntity> findByAmbienteIdAndChave(Long ambienteId, String chave);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from RascunhoDeExtratoEntity r
             where r.ambienteId = :ambienteId and r.chave in :chaves
            """)
    int apagar(@Param("ambienteId") Long ambienteId, @Param("chaves") Collection<String> chaves);
}
