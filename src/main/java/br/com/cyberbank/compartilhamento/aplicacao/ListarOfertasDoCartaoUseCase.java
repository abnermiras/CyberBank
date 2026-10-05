package br.com.cyberbank.compartilhamento.aplicacao;

import java.util.List;

import br.com.cyberbank.ambiente.dominio.Acesso;
import br.com.cyberbank.ambiente.dominio.AcessoRepository;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarOfertasDoCartaoUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final MeioRepository meios;
    private final AcessoRepository acessos;

    public ListarOfertasDoCartaoUseCase(OfertaDeCartaoRepository ofertas, MeioRepository meios,
            AcessoRepository acessos) {
        this.ofertas = ofertas;
        this.meios = meios;
        this.acessos = acessos;
    }

    @Transactional(readOnly = true)
    public List<OfertaDeCartao> executar(Long usuarioId, Long ambienteOrigemId, Long meioId) {
        Acesso acesso = acessos.buscar(usuarioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!acesso.papel().podeCompartilhar()) {
            throw new RegraDeDominioException(CodigoDeErro.SEM_PERMISSAO);
        }
        meios.buscarDoAmbiente(meioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        return ofertas.listarPendentesDoCartao(meioId, ambienteOrigemId);
    }
}
