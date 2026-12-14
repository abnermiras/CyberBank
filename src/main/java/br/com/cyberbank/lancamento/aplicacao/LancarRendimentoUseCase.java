package br.com.cyberbank.lancamento.aplicacao;

import java.time.Clock;
import java.time.LocalDate;

import br.com.cyberbank.categoria.dominio.CategoriaRepository;
import br.com.cyberbank.categoria.dominio.OperacaoDeSistema;
import br.com.cyberbank.categoria.dominio.Sentido;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LancarRendimentoUseCase {

    private final LancamentoRepository lancamentos;
    private final CategoriaRepository categorias;
    private final EventoRepository eventos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public LancarRendimentoUseCase(LancamentoRepository lancamentos,
            CategoriaRepository categorias, EventoRepository eventos, DiaLocal diaLocal,
            Clock relogio) {
        this.lancamentos = lancamentos;
        this.categorias = categorias;
        this.eventos = eventos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public Lancamento executar(Long ambienteId, Long autorId, Long contaId, long valorComSinal,
            LocalDate dia) {

        Long categoriaId = categorias.buscarDeSistema(ambienteId, OperacaoDeSistema.RENDIMENTO,
                        valorComSinal > 0 ? Sentido.ENTRADA : Sentido.SAIDA)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO))
                .id();

        Lancamento rendimento = lancamentos.salvar(Lancamento.deRendimento(ambienteId, contaId,
                categoriaId, autorId, valorComSinal, dia, relogio.instant()));

        eventos.registrar(Evento.doUsuario(ambienteId, autorId, TipoDeEvento.LANCAMENTO_CRIADO,
                Alvo.lancamento(rendimento.id()),
                Evento.dados(
                        "descricao", rendimento.descricao(),
                        "valor", rendimento.valorCentavos(),
                        "sentido", rendimento.sentido().name(),
                        "contaId", contaId,
                        "situacao", rendimento.situacao().name()),
                diaLocal.hoje(), relogio.instant()));
        return rendimento;
    }
}
