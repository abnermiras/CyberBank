package br.com.cyberbank.importacao.persistencia;

import java.util.List;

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
}
