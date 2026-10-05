package br.com.cyberbank.compartilhamento.dominio;

import java.util.List;
import java.util.Optional;

public interface OfertaDeCartaoRepository {

    OfertaDeCartao salvar(OfertaDeCartao oferta);

    Optional<OfertaDeCartao> buscar(Long id);

    Optional<OfertaDeCartao> buscarPendente(Long meioId, String email);

    List<OfertaDeCartao> listarPendentesDoCartao(Long meioId, Long ambienteOrigemId);

    List<OfertaDeCartao> listarPendentesPara(String email);
}
