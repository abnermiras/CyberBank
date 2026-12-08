package br.com.cyberbank.lancamento.aplicacao;

import java.time.Clock;
import java.time.LocalDate;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.Situacao;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LancarUseCase {

    private final LancamentoRepository lancamentos;
    private final ContaRepository contas;
    private final MeioRepository meios;
    private final FaturaRepository faturas;
    private final EscolhaDeCategoria escolhaDeCategoria;
    private final EventoRepository eventos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public LancarUseCase(LancamentoRepository lancamentos, ContaRepository contas,
            MeioRepository meios, FaturaRepository faturas,
            EscolhaDeCategoria escolhaDeCategoria, EventoRepository eventos,
            DiaLocal diaLocal, Clock relogio) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.meios = meios;
        this.faturas = faturas;
        this.escolhaDeCategoria = escolhaDeCategoria;
        this.eventos = eventos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public Lancamento executar(Long ambienteId, Long autorId, Long meioId, Long categoriaId,
            Sentido sentido, Long valorCentavos, LocalDate dataEvento,
            LocalDate dataEfeitoInformada, String descricao, String estabelecimento) {
        return lancar(ambienteId, autorId, meioId, categoriaId, sentido, valorCentavos,
                dataEvento, dataEfeitoInformada, descricao, estabelecimento, null);
    }

    @Transactional
    public Lancamento executarNaFatura(Long ambienteId, Long autorId, Long meioId,
            Long categoriaId, Sentido sentido, Long valorCentavos, LocalDate dataEvento,
            String descricao, Long faturaId) {
        return lancar(ambienteId, autorId, meioId, categoriaId, sentido, valorCentavos,
                dataEvento, null, descricao, null, faturaId);
    }

    private Lancamento lancar(Long ambienteId, Long autorId, Long meioId, Long categoriaId,
            Sentido sentido, Long valorCentavos, LocalDate dataEvento,
            LocalDate dataEfeitoInformada, String descricao, String estabelecimento,
            Long faturaEscolhidaId) {

        Meio meio = meios.buscarAcessivel(meioId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        meio.exigirAtivoParaLancar();

        Conta conta = contas.buscarAcessivel(meio.contaId(), ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        conta.exigirAtivaParaLancar();

        escolhaDeCategoria.exigirEscolhivel(ambienteId, categoriaId, sentido);

        LocalDate hoje = diaLocal.hoje();

        Lancamento aLancar;
        if (meio.temFatura()) {
            Fatura destino = (faturaEscolhidaId == null
                    ? faturas.buscarAbertaDaConta(conta.id())
                    : faturas.buscarAcessivel(faturaEscolhidaId)
                            .filter(fatura -> fatura.contaId().equals(conta.id())))
                    .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

            aLancar = Lancamento.deCompraNoCredito(ambienteId, conta.id(), meio.id(), categoriaId,
                    autorId, sentido, valorCentavos, dataEvento, descricao, destino.id(),
                    estabelecimento, relogio.instant());
        } else if (faturaEscolhidaId != null) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        } else {
            LocalDate dataEfeito = meio.dataEfeitoPara(dataEvento, dataEfeitoInformada);
            Situacao situacao = dataEfeito.isAfter(hoje) ? Situacao.PREVISTO : Situacao.REALIZADO;

            aLancar = Lancamento.doUsuario(ambienteId, conta.id(), meio.id(), categoriaId, autorId,
                    sentido, valorCentavos, dataEvento, dataEfeito, descricao, situacao, null,
                    estabelecimento, relogio.instant());
        }

        Lancamento lancado = lancamentos.salvar(aLancar);

        eventos.registrar(Evento.doUsuario(ambienteId, autorId, TipoDeEvento.LANCAMENTO_CRIADO,
                Alvo.lancamento(lancado.id()),
                Evento.dados(
                        "descricao", lancado.descricao(),
                        "valor", lancado.valorCentavos(),
                        "sentido", lancado.sentido().name(),
                        "contaId", lancado.contaId(),
                        "situacao", lancado.situacao().name()),
                hoje, relogio.instant()));

        return lancado;
    }
}
