package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LinhaDeExtratoLancamentoJpa extends JpaRepository<LinhaDeExtratoLancamentoEntity, Long> {

    @Query("""
            select v.lancamentoId from LinhaDeExtratoLancamentoEntity v
             where v.ambienteId = :ambienteId and v.lancamentoId in :lancamentos
            """)
    List<Long> vinculados(@Param("ambienteId") Long ambienteId,
            @Param("lancamentos") Collection<Long> lancamentos);
}
