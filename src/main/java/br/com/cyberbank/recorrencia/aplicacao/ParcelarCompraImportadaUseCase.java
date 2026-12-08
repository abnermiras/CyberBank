package br.com.cyberbank.recorrencia.aplicacao;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.conta.dominio.ContratoDeCartao;
import br.com.cyberbank.evento.dominio.Alvo;
import br.com.cyberbank.evento.dominio.Evento;
import br.com.cyberbank.evento.dominio.EventoRepository;
import br.com.cyberbank.evento.dominio.TipoDeEvento;
import br.com.cyberbank.fatura.dominio.CicloDaFatura;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.fatura.dominio.StatusDaFatura;
import br.com.cyberbank.lancamento.aplicacao.EscolhaDeCategoria;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.recorrencia.dominio.Parcelamento;
import br.com.cyberbank.recorrencia.dominio.ParcelamentoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ParcelarCompraImportadaUseCase {

    private final ParcelamentoRepository parcelamentos;
    private final LancamentoRepository lancamentos;
    private final MeioRepository meios;
    private final ContaRepository contas;
    private final FaturaRepository faturas;
    private final EscolhaDeCategoria escolhaDeCategoria;
    private final EventoRepository eventos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public ParcelarCompraImportadaUseCase(ParcelamentoRepository parcelamentos,
            LancamentoRepository lancamentos, MeioRepository meios, ContaRepository contas,
            FaturaRepository faturas, EscolhaDeCategoria escolhaDeCategoria,
            EventoRepository eventos, DiaLocal diaLocal, Clock relogio) {
        this.parcelamentos = parcelamentos;
        this.lancamentos = lancamentos;
        this.meios = meios;
        this.contas = contas;
        this.faturas = faturas;
        this.escolhaDeCategoria = escolhaDeCategoria;
        this.eventos = eventos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public Lancamento criar(Long ambienteId, Long autorId, Long meioId, Long categoriaId,
            long valorDaParcelaCentavos, int parcelas, int parcela, LocalDate dataDaParcela,
            String descricao, Fatura faturaDaParcela) {

        Meio cartao = meios.buscarAcessivel(meioId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        cartao.exigirAtivoParaLancar();
        if (!cartao.temFatura()) {
            throw new RegraDeDominioException(CodigoDeErro.MEIO_NAO_PARCELA);
        }
        Conta conta = contas.buscarAcessivel(cartao.contaId(), ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        conta.exigirAtivaParaLancar();
        if (!faturaDaParcela.contaId().equals(conta.id())) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
        escolhaDeCategoria.exigirEscolhivel(ambienteId, categoriaId, Sentido.SAIDA);

        Parcelamento gravado = parcelamentos.salvar(Parcelamento.importado(ambienteId,
                conta.id(), cartao.id(), categoriaId, valorDaParcelaCentavos, parcelas, parcela,
                dataDaParcela, descricao, relogio.instant()));

        List<Lancamento> criadas = lancamentos.salvarTodos(Lancamento.parcelasDeUmaCompra(
                ambienteId, conta.id(), cartao.id(), categoriaId, autorId,
                gravado.valoresQueExistem(), faturasAPartirDe(conta, faturaDaParcela,
                        parcelas - parcela + 1),
                gravado.dataDaCompra(), gravado.descricao(), gravado.id(), relogio.instant()));

        eventos.registrar(Evento.doUsuario(ambienteId, autorId, TipoDeEvento.SERIE_CRIADA,
                Alvo.serie(gravado.id()),
                Evento.dados(
                        "descricao", gravado.descricao(),
                        "valor", gravado.valorDaCompraCentavos(),
                        "sentido", Sentido.SAIDA.name(),
                        "parcelas", gravado.parcelas(),
                        "contaId", conta.id(),
                        "primeiraParcela", criadas.getFirst().valorCentavos()),
                diaLocal.hoje(), relogio.instant()));

        return criadas.getFirst();
    }

    @Transactional
    public Lancamento estenderParaTras(Long ambienteId, Long autorId, Long parcelamentoId,
            Fatura faturaDaParcela) {

        Parcelamento antes = parcelamentos.buscarDoAmbiente(parcelamentoId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!faturaDaParcela.contaId().equals(antes.contaId())) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
        Parcelamento depois = parcelamentos.salvar(antes.comAParcelaAnterior());

        Lancamento criada = lancamentos.salvarTodos(Lancamento.parcelasDeUmaCompra(ambienteId,
                depois.contaId(), depois.meioId(), depois.categoriaId(), autorId,
                List.of(depois.valorDaParcela(depois.primeiraParcela())),
                List.of(faturaDaParcela.id()), depois.dataDaCompra(), depois.descricao(),
                depois.id(), relogio.instant())).getFirst();

        eventos.registrar(Evento.doUsuario(ambienteId, autorId, TipoDeEvento.SERIE_ALTERADA,
                Alvo.serie(depois.id()),
                Evento.dados(
                        "descricao", depois.descricao(),
                        "parcelas", depois.parcelas(),
                        "contaId", depois.contaId(),
                        "primeiraParcela", depois.primeiraParcela()),
                diaLocal.hoje(), relogio.instant()));

        return criada;
    }

    private List<Long> faturasAPartirDe(Conta cartao, Fatura primeira, int quantas) {
        ContratoDeCartao contrato = cartao.exigirContratoDeCartao();
        CicloDaFatura ciclo = new CicloDaFatura(contrato.diaVencimento(),
                contrato.diasAntesFechamento());

        List<Long> destino = new ArrayList<>(quantas);
        destino.add(primeira.id());
        for (int seguinte = 1; seguinte < quantas; seguinte++) {
            YearMonth competencia = primeira.competencia().plusMonths(seguinte);
            destino.add(faturas.buscarDaCompetencia(cartao.id(), competencia)
                    .orElseGet(() -> faturas.salvar(Fatura.nova(cartao.ambienteId(), cartao.id(),
                            ciclo, competencia, StatusDaFatura.FUTURA, relogio.instant())))
                    .id());
        }
        return destino;
    }
}
