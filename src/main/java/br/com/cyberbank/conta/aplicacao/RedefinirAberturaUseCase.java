package br.com.cyberbank.conta.aplicacao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import br.com.cyberbank.categoria.dominio.CategoriaRepository;
import br.com.cyberbank.categoria.dominio.OperacaoDeSistema;
import br.com.cyberbank.categoria.dominio.Sentido;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RedefinirAberturaUseCase {

    private final ContaRepository contas;
    private final LancamentoRepository lancamentos;
    private final CategoriaRepository categorias;
    private final EventoRepository eventos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public RedefinirAberturaUseCase(ContaRepository contas, LancamentoRepository lancamentos,
            CategoriaRepository categorias, EventoRepository eventos, DiaLocal diaLocal,
            Clock relogio) {
        this.contas = contas;
        this.lancamentos = lancamentos;
        this.categorias = categorias;
        this.eventos = eventos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public void executar(Long ambienteId, Long autorId, Long contaId, LocalDate dia,
            long saldoCentavos) {

        Conta conta = contas.buscarDoAmbiente(contaId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        conta.exigirSaldoInicialCompativel(saldoCentavos);

        Optional<Lancamento> atual = lancamentos.buscarAberturaDaConta(contaId);
        if (saldoCentavos == 0) {
            atual.ifPresent(abertura -> {
                lancamentos.excluir(abertura.id(), ambienteId);
                registrar(ambienteId, autorId, TipoDeEvento.LANCAMENTO_EXCLUIDO, abertura,
                        List.of(Evento.dados("descricao", abertura.descricao(),
                                "valor", abertura.valorCentavos())));
            });
            return;
        }

        Long categoriaId = categorias.buscarDeSistema(ambienteId,
                        OperacaoDeSistema.SALDO_DE_ABERTURA,
                        saldoCentavos > 0 ? Sentido.ENTRADA : Sentido.SAIDA)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO))
                .id();

        if (atual.isEmpty()) {
            Lancamento criada = lancamentos.salvar(Lancamento.deAbertura(ambienteId, contaId,
                    categoriaId, autorId, saldoCentavos, dia, diaLocal.hoje(), relogio.instant()));
            registrar(ambienteId, autorId, TipoDeEvento.LANCAMENTO_CRIADO, criada,
                    List.of(Evento.dados("descricao", criada.descricao(),
                            "valor", criada.valorCentavos(),
                            "sentido", criada.sentido().name(),
                            "contaId", contaId,
                            "situacao", criada.situacao().name())));
            return;
        }

        Lancamento antes = atual.get();
        Lancamento depois = lancamentos.salvar(
                antes.comAberturaRedefinida(categoriaId, saldoCentavos, dia));
        registrar(ambienteId, autorId, TipoDeEvento.LANCAMENTO_EDITADO, depois, List.of(
                Evento.dados("descricao", depois.descricao()),
                Evento.deParaDe("sentido", antes.sentido().name(), depois.sentido().name()),
                Evento.deParaDe("valor", antes.valorCentavos(), depois.valorCentavos()),
                Evento.deParaDe("dataEvento", antes.dataEvento().toString(),
                        depois.dataEvento().toString())));
    }

    private void registrar(Long ambienteId, Long autorId, TipoDeEvento tipo,
            Lancamento abertura, List<Map<String, Object>> dados) {
        eventos.registrar(Evento.doUsuario(ambienteId, autorId, tipo,
                Alvo.lancamento(abertura.id()), Evento.reunir(dados), diaLocal.hoje(),
                relogio.instant()));
    }
}
