package br.com.cyberbank.compartilhamento.aplicacao;

import java.time.Clock;

import br.com.cyberbank.ambiente.dominio.Acesso;
import br.com.cyberbank.ambiente.dominio.AcessoRepository;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartaoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelarOfertaDeCartaoUseCase {

    private final OfertaDeCartaoRepository ofertas;
    private final AcessoRepository acessos;
    private final Clock relogio;

    public CancelarOfertaDeCartaoUseCase(OfertaDeCartaoRepository ofertas,
            AcessoRepository acessos, Clock relogio) {
        this.ofertas = ofertas;
        this.acessos = acessos;
        this.relogio = relogio;
    }

    @Transactional
    public void executar(Long usuarioId, Long ambienteId, Long meioId, Long ofertaId) {
        Acesso acesso = acessos.buscar(usuarioId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        OfertaDeCartao oferta = ofertas.buscar(ofertaId)
                .filter(encontrada -> encontrada.meioId().equals(meioId))
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        ofertas.salvar(oferta.canceladaPor(ambienteId, acesso.papel().podeCompartilhar(),
                relogio.instant()));
    }
}
