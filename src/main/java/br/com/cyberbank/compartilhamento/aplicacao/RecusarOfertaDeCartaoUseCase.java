package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Clock;

import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecusarOfertaDeCartaoUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final UsuarioRepository usuarios;
    private final Clock relogio;

    public RecusarOfertaDeCartaoUseCase(OfertaDeCartaoRepository ofertas,
            UsuarioRepository usuarios, Clock relogio) {
        this.ofertas = ofertas;
        this.usuarios = usuarios;
        this.relogio = relogio;
    }

    @Transactional
    public void executar(Long usuarioId, Long ofertaId) {
        Usuario usuario = usuarios.buscarPorId(usuarioId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_AUTENTICADO));
        OfertaDeCartao oferta = ofertas.buscar(ofertaId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        ofertas.salvar(oferta.recusadaPor(usuario.email(), relogio.instant()));
    }
}
