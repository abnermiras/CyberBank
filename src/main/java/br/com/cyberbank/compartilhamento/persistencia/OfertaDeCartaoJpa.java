package br.com.cyberbank.compartilhamento.persistencia;

import java.util.List;
import java.util.Optional;

import br.com.cyberbank.compartilhamento.dominio.SituacaoDaOferta;

import org.springframework.data.jpa.repository.JpaRepository;

interface OfertaDeCartaoJpa extends JpaRepository<OfertaDeCartaoEntity, Long> {

    Optional<OfertaDeCartaoEntity> findByMeioIdAndEmailAndSituacao(Long meioId, String email,
            SituacaoDaOferta situacao);

    List<OfertaDeCartaoEntity> findByMeioIdAndAmbienteOrigemIdAndSituacaoOrderByCriadaEmAscIdAsc(
            Long meioId, Long ambienteOrigemId, SituacaoDaOferta situacao);

    List<OfertaDeCartaoEntity> findByEmailAndSituacaoOrderByCriadaEmAscIdAsc(String email,
            SituacaoDaOferta situacao);
}
