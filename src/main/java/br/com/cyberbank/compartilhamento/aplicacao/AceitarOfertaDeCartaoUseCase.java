package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Clock;
import java.time.Instant;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AcessoRepository;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.compartilhamento.dominio.CompartilhamentoRepository;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.contexto.ContextoDoBanco;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AceitarOfertaDeCartaoUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final CompartilhamentoRepository compartilhamentos;
    private final AcessoRepository acessos;
    private final AmbienteRepository ambientes;
    private final UsuarioRepository usuarios;
    private final EventoRepository eventos;
    private final ContextoDoBanco contextoDoBanco;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public AceitarOfertaDeCartaoUseCase(OfertaDeCartaoRepository ofertas,
            CompartilhamentoRepository compartilhamentos, AcessoRepository acessos,
            AmbienteRepository ambientes, UsuarioRepository usuarios, EventoRepository eventos,
            ContextoDoBanco contextoDoBanco, DiaLocal diaLocal, Clock relogio) {
        this.ofertas = ofertas;
        this.compartilhamentos = compartilhamentos;
        this.acessos = acessos;
        this.ambientes = ambientes;
        this.usuarios = usuarios;
        this.eventos = eventos;
        this.contextoDoBanco = contextoDoBanco;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public Compartilhamento executar(Long usuarioId, Long ofertaId, Long ambienteDestinoId) {
        Instant agora = relogio.instant();
        Usuario usuario = usuarios.buscarPorId(usuarioId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_AUTENTICADO));
        OfertaDeCartao oferta = ofertas.buscar(ofertaId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        boolean podeAlterarODestino = ambienteDestinoId != null
                && acessos.buscar(usuarioId, ambienteDestinoId)
                        .map(acesso -> acesso.papel().podeAlterarODado())
                        .orElse(false);
        boolean destinoJaRecebeuOCartao = podeAlterarODestino
                && compartilhamentos.buscarDoCartao(oferta.meioId(), ambienteDestinoId)
                        .isPresent();

        OfertaDeCartao.Aceite aceite = oferta.aceitaPor(usuario.email(), usuarioId,
                ambienteDestinoId, podeAlterarODestino, destinoJaRecebeuOCartao, agora);

        Compartilhamento gravado = compartilhamentos.salvar(aceite.vinculo());
        ofertas.salvar(aceite.oferta());

        contextoDoBanco.definirAmbiente(ambienteDestinoId);
        eventos.registrar(Evento.doUsuario(ambienteDestinoId, usuarioId,
                TipoDeEvento.VINCULO_CRIADO, Alvo.meio(oferta.meioId()),
                Evento.dados("cartao", oferta.cartao(),
                        "origemId", oferta.ambienteOrigemId(),
                        "origem", nome(oferta.ambienteOrigemId()),
                        "destinoId", ambienteDestinoId,
                        "destino", nome(ambienteDestinoId),
                        "aceito", true),
                diaLocal.hoje(), agora));

        return gravado;
    }

    private String nome(Long ambienteId) {
        return ambientes.buscar(ambienteId).map(Ambiente::nome).orElse(null);
    }
}
