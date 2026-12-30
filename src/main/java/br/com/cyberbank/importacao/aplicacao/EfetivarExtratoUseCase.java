package br.com.cyberbank.importacao.aplicacao;

import java.util.ArrayList;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.conta.aplicacao.RedefinirAberturaUseCase;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.CasamentoPossivel;
import br.com.cyberbank.importacao.dominio.DecisaoDoExtrato;
import br.com.cyberbank.importacao.dominio.ExtratoImportadoRepository;
import br.com.cyberbank.importacao.dominio.LinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.LoteDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtratoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeLinhaDeExtrato;
import br.com.cyberbank.lancamento.aplicacao.LancarRendimentoUseCase;
import br.com.cyberbank.lancamento.aplicacao.LancarUseCase;
import br.com.cyberbank.lancamento.aplicacao.TransferirUseCase;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EfetivarExtratoUseCase {

    public record LinhaEfetivada(String chave, DecisaoDoExtrato decisao,
                                 List<Long> lancamentoIds) {
    }

    public record ExtratoEfetivado(List<LinhaEfetivada> itens, List<String> ignoradas,
                                   boolean aberturaRedefinida, long saldoDoSistemaCentavos) {
    }

    private final ContaRepository contas;
    private final MeioRepository meios;
    private final LancamentoRepository lancamentos;
    private final ExtratoImportadoRepository extratos;
    private final RascunhoDeExtratoRepository rascunhos;
    private final ConciliacaoDoExtrato conciliacao;
    private final AberturaPeloExtrato abertura;
    private final RedefinirAberturaUseCase redefinirAbertura;
    private final LancarUseCase lancar;
    private final LancarRendimentoUseCase lancarRendimento;
    private final TransferirUseCase transferir;

    public EfetivarExtratoUseCase(ContaRepository contas, MeioRepository meios,
            LancamentoRepository lancamentos, ExtratoImportadoRepository extratos,
            RascunhoDeExtratoRepository rascunhos, ConciliacaoDoExtrato conciliacao,
            AberturaPeloExtrato abertura, RedefinirAberturaUseCase redefinirAbertura,
            LancarUseCase lancar, LancarRendimentoUseCase lancarRendimento,
            TransferirUseCase transferir) {
        this.contas = contas;
        this.meios = meios;
        this.lancamentos = lancamentos;
        this.extratos = extratos;
        this.rascunhos = rascunhos;
        this.conciliacao = conciliacao;
        this.abertura = abertura;
        this.redefinirAbertura = redefinirAbertura;
        this.lancar = lancar;
        this.lancarRendimento = lancarRendimento;
        this.transferir = transferir;
    }

    @Transactional
    public ExtratoEfetivado executar(Long ambienteId, Long autorId, LoteDeExtrato lote) {
        Long contaId = LerExtratoOfxUseCase.contaCorrente(contas, ambienteId, lote.contaId()).id();

        List<String> chaves = new ArrayList<>(lote.ignoradas());
        lote.itens().forEach(item -> chaves.add(item.chave()));
        if (!extratos.estados(ambienteId, chaves).isEmpty()) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
        List<CasamentoPossivel> possiveis = conciliacao.possiveis(ambienteId, contaId, lote.de(),
                lote.ate());

        boolean redefinida = lote.redefinirAbertura()
                && redefinir(ambienteId, autorId, contaId, lote);

        List<LinhaEfetivada> efetivadas = new ArrayList<>(lote.itens().size());
        for (LoteDeExtrato.Item item : lote.itens()) {
            List<Long> ids = efetivar(ambienteId, autorId, contaId, item, possiveis);
            extratos.gravar(ambienteId, contaId, item.chave(),
                    item.decisao() == DecisaoDoExtrato.CASAR, ids);
            efetivadas.add(new LinhaEfetivada(item.chave(), item.decisao(), ids));
        }
        lote.ignoradas().forEach(chave -> extratos.gravarIgnorada(ambienteId, contaId, chave));
        rascunhos.apagar(ambienteId, chaves);

        return new ExtratoEfetivado(List.copyOf(efetivadas), lote.ignoradas(), redefinida,
                lancamentos.saldoRealizadoDaConta(contaId, lote.ate()));
    }

    private boolean redefinir(Long ambienteId, Long autorId, Long contaId, LoteDeExtrato lote) {
        return abertura.propor(ambienteId, contaId, lote.de(), lote.saldoInicialCentavos())
                .map(proposta -> {
                    redefinirAbertura.executar(ambienteId, autorId, contaId, proposta.dia(),
                            proposta.saldoCentavos());
                    return true;
                })
                .orElse(false);
    }

    private List<Long> efetivar(Long ambienteId, Long autorId, Long contaId,
            LoteDeExtrato.Item item, List<CasamentoPossivel> possiveis) {

        return switch (item.decisao()) {
            case CASAR -> {
                LinhaDeExtrato linha = item.comoLinha();
                if (possiveis.stream().noneMatch(possivel -> possivel.serveA(linha)
                        && possivel.temExatamente(item.lancamentoIds()))) {
                    throw new RegraDeDominioException(CodigoDeErro.CASAMENTO_INVALIDO);
                }
                yield item.lancamentoIds();
            }
            case TRANSFERIR -> {
                OutraConta.exigir(contas, ambienteId, contaId, item.outraContaId());
                boolean sai = item.valorCentavos() < 0;
                yield transferir.executar(ambienteId, autorId,
                                sai ? contaId : item.outraContaId(),
                                sai ? item.outraContaId() : contaId,
                                Math.abs(item.valorCentavos()), item.data(),
                                item.descricao().trim()).stream()
                        .filter(lado -> contaId.equals(lado.contaId()))
                        .map(Lancamento::id)
                        .toList();
            }
            case LANCAR -> List.of(item.tipo() == TipoDeLinhaDeExtrato.RENDIMENTO
                    ? lancarRendimento.executar(ambienteId, autorId, contaId,
                            item.valorCentavos(), item.data()).id()
                    : lancarComum(ambienteId, autorId, contaId, item));
            case IGNORAR, ADIAR -> throw new IllegalArgumentException(item.decisao().name());
        };
    }

    private Long lancarComum(Long ambienteId, Long autorId, Long contaId,
            LoteDeExtrato.Item item) {
        meios.buscarAcessivel(item.meioId(), ambienteId)
                .filter(meio -> contaId.equals(meio.contaId()))
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        return lancar.executar(ambienteId, autorId, item.meioId(), item.categoriaId(),
                item.valorCentavos() < 0 ? Sentido.SAIDA : Sentido.ENTRADA,
                Math.abs(item.valorCentavos()), item.data(), item.data(), item.descricao(),
                null).id();
    }
}
