package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Clock;

import br.com.cyberbank.ambiente.dominio.Acesso;
import br.com.cyberbank.ambiente.dominio.AcessoRepository;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OferecerCartaoUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final MeioRepository meios;
    private final ContaRepository contas;
    private final AcessoRepository acessos;
    private final UsuarioRepository usuarios;
    private final Clock relogio;

    public OferecerCartaoUseCase(OfertaDeCartaoRepository ofertas, MeioRepository meios,
            ContaRepository contas, AcessoRepository acessos, UsuarioRepository usuarios,
            Clock relogio) {
        this.ofertas = ofertas;
        this.meios = meios;
        this.contas = contas;
        this.acessos = acessos;
        this.usuarios = usuarios;
        this.relogio = relogio;
    }

    @Transactional
    public OfertaDeCartao executar(Long usuarioId, Long ambienteOrigemId, Long meioId,
            String email) {

        Acesso quemOferece = acessos.buscar(usuarioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        Usuario usuario = usuarios.buscarPorId(usuarioId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_AUTENTICADO));

        Meio cartao = meios.buscarDoAmbiente(meioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        Conta contrato = contas.buscarDoAmbiente(cartao.contaId(), ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        Usuario.exigirEmailValido(email);
        String normalizado = Usuario.normalizarEmail(email);

        return ofertas.salvar(OfertaDeCartao.nova(meioId, cartao.temFatura(),
                RotuloDoCartao.de(contrato, cartao), ambienteOrigemId,
                quemOferece.papel().podeCompartilhar(), normalizado, usuario.email(),
                ofertas.buscarPendente(meioId, normalizado).isPresent(), usuarioId,
                relogio.instant()));
    }
}
