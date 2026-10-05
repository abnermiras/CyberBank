package br.com.cyberbank.compartilhamento.persistencia;

import java.util.List;
import java.util.Optional;

import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.compartilhamento.dominio.SituacaoDaOferta;

import org.springframework.stereotype.Repository;

@Repository
public class OfertaDeCartaoRepositoryJpa implements OfertaDeCartaoRepository {

    private final OfertaDeCartaoJpa jpa;

    OfertaDeCartaoRepositoryJpa(OfertaDeCartaoJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public OfertaDeCartao salvar(OfertaDeCartao o) {
        return paraDominio(jpa.saveAndFlush(new OfertaDeCartaoEntity(o.id(), o.meioId(),
                o.ambienteOrigemId(), o.cartao(), o.email(), o.situacao(), o.oferecidaPor(),
                o.criadaEm(), o.respondidaEm())));
    }

    @Override
    public Optional<OfertaDeCartao> buscar(Long id) {
        return jpa.findById(id).map(OfertaDeCartaoRepositoryJpa::paraDominio);
    }

    @Override
    public Optional<OfertaDeCartao> buscarPendente(Long meioId, String email) {
        return jpa.findByMeioIdAndEmailAndSituacao(meioId, email, SituacaoDaOferta.PENDENTE)
                .map(OfertaDeCartaoRepositoryJpa::paraDominio);
    }

    @Override
    public List<OfertaDeCartao> listarPendentesDoCartao(Long meioId, Long ambienteOrigemId) {
        return jpa.findByMeioIdAndAmbienteOrigemIdAndSituacaoOrderByCriadaEmAscIdAsc(meioId,
                ambienteOrigemId, SituacaoDaOferta.PENDENTE).stream()
                .map(OfertaDeCartaoRepositoryJpa::paraDominio)
                .toList();
    }

    @Override
    public List<OfertaDeCartao> listarPendentesPara(String email) {
        return jpa.findByEmailAndSituacaoOrderByCriadaEmAscIdAsc(email, SituacaoDaOferta.PENDENTE)
                .stream()
                .map(OfertaDeCartaoRepositoryJpa::paraDominio)
                .toList();
    }

    private static OfertaDeCartao paraDominio(OfertaDeCartaoEntity e) {
        return new OfertaDeCartao(e.getId(), e.getMeioId(), e.getAmbienteOrigemId(),
                e.getCartao(), e.getEmail(), e.getSituacao(), e.getOferecidaPor(),
                e.getCriadaEm(), e.getRespondidaEm());
    }
}
