package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Clock;

import br.com.cyberbank.ambiente.dominio.Acesso;
import br.com.cyberbank.ambiente.dominio.AcessoRepository;
import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.compartilhamento.dominio.CompartilhamentoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompartilharCartaoUseCase {

    private final CompartilhamentoRepository compartilhamentos;
    private final MeioRepository meios;
    private final ContaRepository contas;
    private final AcessoRepository acessos;
    private final AmbienteRepository ambientes;
    private final EventoRepository eventos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public CompartilharCartaoUseCase(CompartilhamentoRepository compartilhamentos,
            MeioRepository meios, ContaRepository contas, AcessoRepository acessos,
            AmbienteRepository ambientes, EventoRepository eventos, DiaLocal diaLocal,
            Clock relogio) {
        this.compartilhamentos = compartilhamentos;
        this.meios = meios;
        this.contas = contas;
        this.acessos = acessos;
        this.ambientes = ambientes;
        this.eventos = eventos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public Compartilhamento executar(Long usuarioId, Long ambienteOrigemId, Long meioId,
            Long ambienteDestinoId) {

        Acesso acessoNaOrigem = acessos.buscar(usuarioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!acessoNaOrigem.papel().podeCompartilhar()) {
            throw new RegraDeDominioException(CodigoDeErro.SEM_PERMISSAO);
        }

        Meio cartao = meios.buscarDoAmbiente(meioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        Conta contrato = contas.buscarDoAmbiente(cartao.contaId(), ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        boolean podeAlterarODestino = ambienteDestinoId != null
                && acessos.buscar(usuarioId, ambienteDestinoId)
                        .map(acesso -> acesso.papel().podeAlterarODado())
                        .orElse(false);

        Compartilhamento novo = Compartilhamento.deCartao(meioId, cartao.temFatura(),
                ambienteOrigemId, ambienteDestinoId, podeAlterarODestino, usuarioId,
                relogio.instant());

        if (compartilhamentos.buscarDoCartao(meioId, ambienteDestinoId).isPresent()) {
            throw new RegraDeDominioException(CodigoDeErro.COMPARTILHAMENTO_JA_EXISTE);
        }

        Compartilhamento gravado = compartilhamentos.salvar(novo);

        String nomeDoDestino = ambientes.buscar(ambienteDestinoId).map(Ambiente::nome).orElse(null);
        eventos.registrar(Evento.doUsuario(ambienteOrigemId, usuarioId,
                TipoDeEvento.VINCULO_CRIADO, Alvo.meio(meioId),
                Evento.dados("cartao", RotuloDoCartao.de(contrato, cartao),
                        "destinoId", ambienteDestinoId, "destino", nomeDoDestino),
                diaLocal.hoje(), relogio.instant()));

        return gravado;
    }
}
