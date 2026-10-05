package br.com.cyberbank.compartilhamento.aplicacao;

import java.util.List;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarOfertasRecebidasUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final AmbienteRepository ambientes;
    private final UsuarioRepository usuarios;

    public ListarOfertasRecebidasUseCase(OfertaDeCartaoRepository ofertas,
            AmbienteRepository ambientes, UsuarioRepository usuarios) {
        this.ofertas = ofertas;
        this.ambientes = ambientes;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public List<OfertaRecebida> executar(Long usuarioId) {
        Usuario usuario = usuarios.buscarPorId(usuarioId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_AUTENTICADO));

        return ofertas.listarPendentesPara(usuario.email()).stream()
                .map(oferta -> new OfertaRecebida(oferta,
                        ambientes.buscar(oferta.ambienteOrigemId()).map(Ambiente::nome)
                                .orElse(""),
                        usuarios.buscarPorId(oferta.oferecidaPor()).map(Usuario::nome)
                                .orElse("")))
                .toList();
    }
}
