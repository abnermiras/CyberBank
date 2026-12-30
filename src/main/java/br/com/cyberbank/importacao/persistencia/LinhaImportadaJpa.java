package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LinhaImportadaJpa extends JpaRepository<LinhaImportadaEntity, Long> {

    List<LinhaImportadaEntity> findByAmbienteIdAndDocumentoIdOrderByPosicao(Long ambienteId,
            Long documentoId);

    List<LinhaImportadaEntity> findByAmbienteIdOrderByDocumentoIdAscPosicaoAsc(Long ambienteId);

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from LinhaImportadaEntity l
             where l.ambienteId = :ambienteId and l.documentoId = :documentoId
            """)
    int apagarDoDocumento(@Param("ambienteId") Long ambienteId,
            @Param("documentoId") Long documentoId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update LinhaImportadaEntity l set l.ignorada = :ignorada
             where l.ambienteId = :ambienteId and l.documentoId = :documentoId
               and l.posicao in :posicoes
            """)
    int marcar(@Param("ambienteId") Long ambienteId, @Param("documentoId") Long documentoId,
            @Param("posicoes") Collection<Integer> posicoes, @Param("ignorada") boolean ignorada);
}
