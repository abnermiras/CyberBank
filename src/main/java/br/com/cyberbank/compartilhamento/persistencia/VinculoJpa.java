package br.com.cyberbank.compartilhamento.persistencia;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface VinculoJpa extends JpaRepository<VinculoEntity, Long> {

    Optional<VinculoEntity> findByContaIdAndAmbienteDestinoId(Long contaId, Long ambienteDestinoId);

    Optional<VinculoEntity> findByMeioIdAndAmbienteDestinoId(Long meioId, Long ambienteDestinoId);

    List<VinculoEntity> findByContaIdAndAmbienteOrigemIdOrderByIdAsc(Long contaId,
            Long ambienteOrigemId);

    List<VinculoEntity> findByMeioIdAndAmbienteOrigemIdOrderByIdAsc(Long meioId,
            Long ambienteOrigemId);

    List<VinculoEntity> findByAmbienteDestinoIdOrderByIdAsc(Long ambienteDestinoId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from VinculoEntity v where v.id = :id")
    int apagar(@Param("id") Long id);
}
