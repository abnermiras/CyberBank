package br.com.cyberbank.importacao.persistencia;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface DocumentoImportadoJpa extends JpaRepository<DocumentoImportadoEntity, Long> {

    Optional<DocumentoImportadoEntity> findByIdAndAmbienteId(Long id, Long ambienteId);

    List<DocumentoImportadoEntity> findByAmbienteId(Long ambienteId);

    Optional<DocumentoImportadoEntity> findByAmbienteIdAndFonteAndIdentidade(Long ambienteId,
            TipoDeDocumento fonte, String identidade);

    Optional<DocumentoImportadoEntity> findByAmbienteIdAndFonteAndContaIdAndDe(Long ambienteId,
            TipoDeDocumento fonte, Long contaId, LocalDate de);

    @Query("""
            select d.id from DocumentoImportadoEntity d, LinhaImportadaEntity l
             where l.documentoId = d.id and d.ambienteId = :ambienteId
               and l.ambienteId = :ambienteId and d.fonte = :fonte and d.contaId = :contaId
               and l.chave in :chaves
             group by d.id
             order by count(l.id) desc, d.id desc
            """)
    List<Long> comLinhasEmComum(@Param("ambienteId") Long ambienteId,
            @Param("fonte") TipoDeDocumento fonte, @Param("contaId") Long contaId,
            @Param("chaves") Collection<String> chaves, Limit limite);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from DocumentoImportadoEntity d
             where d.ambienteId = :ambienteId and d.id = :id
            """)
    int apagar(@Param("ambienteId") Long ambienteId, @Param("id") Long id);
}
