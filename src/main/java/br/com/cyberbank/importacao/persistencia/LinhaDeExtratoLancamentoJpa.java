package br.com.cyberbank.importacao.persistencia;

import java.util.Collection;
import java.util.List;

import br.com.cyberbank.importacao.dominio.VinculoDaLinha;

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

    @Query("""
            select new br.com.cyberbank.importacao.dominio.VinculoDaLinha(
                   l.chave, v.lancamentoId, l.casada)
              from LinhaDeExtratoLancamentoEntity v, LinhaDeExtratoEntity l
             where l.id = v.linhaId and v.ambienteId = :ambienteId
               and l.ambienteId = :ambienteId and l.chave in :chaves
             order by v.id
            """)
    List<VinculoDaLinha> dasLinhas(@Param("ambienteId") Long ambienteId,
            @Param("chaves") Collection<String> chaves);
}
