package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.fatura.aplicacao.EncerramentoDaFatura;
import br.com.cyberbank.fatura.aplicacao.NumerosDasFaturas;
import br.com.cyberbank.fatura.aplicacao.PagarFaturaUseCase;
import br.com.cyberbank.fatura.aplicacao.UltimoPagamentoDaFatura;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.fatura.dominio.StatusDaFatura;
import br.com.cyberbank.importacao.dominio.EstadoDoItemOfx;
import br.com.cyberbank.importacao.dominio.LinhaDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.LoteDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.ParcelaLida;
import br.com.cyberbank.importacao.dominio.RascunhoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.aplicacao.LancarUseCase;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.recorrencia.aplicacao.ParcelarCompraImportadaUseCase;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LancarItensDeFaturaOfxUseCase {

    public record ItemLancado(String chave, Long lancamentoId, boolean casado,
                              Long parcelamentoId) {
    }

    public record PagamentoFeito(Long contaPagadoraId, LocalDate dia, long valorCentavos,
                                 boolean complementar) {
    }

    public record LoteLancado(Long faturaId, boolean faturaCriada, List<ItemLancado> itens,
                              List<String> ignorados, PagamentoFeito pagamento) {
    }

    private final ContaRepository contas;
    private final MeioRepository meios;
    private final FaturaRepository faturas;
    private final OrigemRepository origens;
    private final ConciliacaoDaFaturaOfx conciliacao;
    private final LancarUseCase lancar;
    private final ParcelarCompraImportadaUseCase parcelar;
    private final PagarFaturaUseCase pagar;
    private final EncerramentoDaFatura encerramento;
    private final NumerosDasFaturas numeros;
    private final UltimoPagamentoDaFatura ultimoPagamento;
    private final RascunhoRepository rascunhos;
    private final DiaLocal diaLocal;
    private final Clock relogio;

    public LancarItensDeFaturaOfxUseCase(ContaRepository contas, MeioRepository meios,
            FaturaRepository faturas, OrigemRepository origens,
            ConciliacaoDaFaturaOfx conciliacao, LancarUseCase lancar,
            ParcelarCompraImportadaUseCase parcelar, PagarFaturaUseCase pagar,
            EncerramentoDaFatura encerramento, NumerosDasFaturas numeros,
            UltimoPagamentoDaFatura ultimoPagamento, RascunhoRepository rascunhos,
            DiaLocal diaLocal, Clock relogio) {
        this.contas = contas;
        this.meios = meios;
        this.faturas = faturas;
        this.origens = origens;
        this.conciliacao = conciliacao;
        this.lancar = lancar;
        this.parcelar = parcelar;
        this.pagar = pagar;
        this.encerramento = encerramento;
        this.numeros = numeros;
        this.ultimoPagamento = ultimoPagamento;
        this.rascunhos = rascunhos;
        this.diaLocal = diaLocal;
        this.relogio = relogio;
    }

    @Transactional
    public LoteLancado executar(Long ambienteId, Long autorId, LoteDeFaturaOfx lote) {
        Conta cartao = LerFaturaOfxUseCase.cartaoDoAmbiente(contas, ambienteId, lote.contaId());
        Meio meio = meios.buscarAcessivel(lote.meioId(), ambienteId)
                .filter(achado -> achado.contaId().equals(cartao.id()) && achado.temFatura())
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        FaturaParaImportar escolhida = conciliacao.faturasDoCartao(cartao).stream()
                .filter(fatura -> fatura.competencia().equals(lote.competencia()))
                .findFirst()
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.FATURA_NAO_IMPORTAVEL));

        List<String> chaves = new ArrayList<>(lote.ignorados());
        lote.itens().forEach(item -> chaves.add(item.chave()));
        if (!origens.documentosLancados(ambienteId, TipoDeDocumento.OFX_CARTAO, chaves).isEmpty()
                || !origens.documentosIgnorados(ambienteId, chaves).isEmpty()) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
        if (!lote.temLancavel()) {
            gravarIgnoradas(ambienteId, lote, chaves);
            return new LoteLancado(null, false, List.of(), lote.ignorados(), null);
        }
        exigirPagamentoCoerente(escolhida, lote);

        List<ItemDaFaturaOfx> estados = conciliacao.estados(ambienteId, cartao,
                lote.itens().stream().map(LancarItensDeFaturaOfxUseCase::comoLinha).toList());

        Fatura fatura = escolhida.aCriar()
                ? faturas.salvar(Fatura.nova(cartao.ambienteId(), cartao.id(),
                        ConciliacaoDaFaturaOfx.cicloDe(cartao), escolhida.competencia(),
                        StatusDaFatura.FECHADA, relogio.instant()))
                : faturas.buscarDaCompetencia(cartao.id(), escolhida.competencia())
                        .orElseThrow(() -> new RegraDeDominioException(
                                CodigoDeErro.FATURA_NAO_IMPORTAVEL));
        boolean pagaAntes = !escolhida.aCriar() && fatura.status() == StatusDaFatura.FECHADA
                && numeros.de(fatura).numeros().quitada();

        List<ItemLancado> lancados = new ArrayList<>(lote.itens().size());
        for (int i = 0; i < lote.itens().size(); i++) {
            lancados.add(lancarItem(ambienteId, autorId, meio, fatura, lote.itens().get(i),
                    estados.get(i)));
        }
        gravarIgnoradas(ambienteId, lote, chaves);

        PagamentoFeito pagamento = pagarOQueFalta(ambienteId, autorId, lote, fatura,
                escolhida.aCriar(), pagaAntes);
        if (pagamento == null && fatura.status() == StatusDaFatura.FECHADA) {
            encerramento.liquidarSeEncerrou(ambienteId, autorId, fatura, diaLocal.hoje());
        }
        return new LoteLancado(fatura.id(), escolhida.aCriar(), List.copyOf(lancados),
                lote.ignorados(), pagamento);
    }

    private void gravarIgnoradas(Long ambienteId, LoteDeFaturaOfx lote, List<String> chaves) {
        for (String ignorada : lote.ignorados()) {
            origens.gravarIgnoradaDoOfx(ambienteId, ignorada);
        }
        rascunhos.apagar(ambienteId, chaves);
    }

    private PagamentoFeito pagarOQueFalta(Long ambienteId, Long autorId, LoteDeFaturaOfx lote,
            Fatura fatura, boolean criada, boolean pagaAntes) {

        if (!criada && !pagaAntes) {
            return null;
        }
        long aPagar = numeros.de(fatura).numeros().aPagarCentavos();
        if (aPagar <= 0) {
            return null;
        }
        Optional<LoteDeFaturaOfx.Pagamento> achado = criada
                ? Optional.of(lote.pagamento())
                : ultimoPagamento.de(ambienteId, fatura.id())
                        .map(anterior -> new LoteDeFaturaOfx.Pagamento(anterior.contaPagadoraId(),
                                anterior.dia()));
        if (achado.isEmpty()) {
            return null;
        }
        LoteDeFaturaOfx.Pagamento origem = achado.get();
        pagar.executar(ambienteId, autorId, fatura.id(), origem.contaId(), aPagar, origem.data());
        return new PagamentoFeito(origem.contaId(), origem.data(), aPagar, !criada);
    }

    private ItemLancado lancarItem(Long ambienteId, Long autorId, Meio meio, Fatura fatura,
            LoteDeFaturaOfx.Item item, ItemDaFaturaOfx estado) {

        if (item.casa()) {
            boolean casaDeVerdade = item.casarCom().equals(estado.lancamentoId())
                    && (estado.estado() == EstadoDoItemOfx.LANCADO_A_MAO
                            || estado.estado() == EstadoDoItemOfx.PARCELA_EXISTENTE);
            if (!casaDeVerdade) {
                throw new RegraDeDominioException(CodigoDeErro.CASAMENTO_INVALIDO);
            }
            origens.gravarDoOfx(ambienteId, item.chave(), item.compra(), item.casarCom(),
                    true);
            return new ItemLancado(item.chave(), item.casarCom(), true, estado.parcelamentoId());
        }

        if (item.ehParcela()) {
            Lancamento parcela = switch (estado.estado()) {
                case PARCELA_NOVA -> parcelar.criar(ambienteId, autorId, meio.id(),
                        item.categoriaId(), Math.abs(item.valorCentavos()), item.parcelas(),
                        item.parcela(), item.data(), item.descricao(), fatura);
                case PARCELA_ANTERIOR -> parcelar.estenderParaTras(ambienteId, autorId,
                        estado.parcelamentoId(), fatura);
                default -> throw new RegraDeDominioException(CodigoDeErro.CASAMENTO_INVALIDO);
            };
            origens.gravarDoOfx(ambienteId, item.chave(), item.compra(), parcela.id(), false);
            return new ItemLancado(item.chave(), parcela.id(), false, parcela.parcelamentoId());
        }

        Lancamento lancado = lancar.executarNaFatura(ambienteId, autorId, meio.id(),
                item.categoriaId(), item.valorCentavos() < 0 ? Sentido.SAIDA : Sentido.ENTRADA,
                Math.abs(item.valorCentavos()), item.data(), item.descricao(), fatura.id());
        origens.gravarDoOfx(ambienteId, item.chave(), null, lancado.id(), false);
        return new ItemLancado(item.chave(), lancado.id(), false, null);
    }

    private static void exigirPagamentoCoerente(FaturaParaImportar escolhida,
            LoteDeFaturaOfx lote) {
        if (escolhida.aCriar() && lote.pagamento() == null) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("pagamento", "OBRIGATORIO",
                    "A fatura do passado nasce com o pagamento dela.")));
        }
        if (!escolhida.aCriar() && lote.pagamento() != null) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("pagamento", "NAO_SE_APLICA",
                    "Só a fatura que a importação cria recebe o pagamento aqui.")));
        }
    }

    private static LinhaDeFaturaOfx comoLinha(LoteDeFaturaOfx.Item item) {
        return new LinhaDeFaturaOfx(item.chave(), item.data(), item.descricao(),
                item.valorCentavos(),
                item.ehParcela() ? new ParcelaLida(item.parcela(), item.parcelas(), "") : null,
                item.compra());
    }
}
