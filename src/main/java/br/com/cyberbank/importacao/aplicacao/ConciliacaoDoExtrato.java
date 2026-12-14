package br.com.cyberbank.importacao.aplicacao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import br.com.cyberbank.importacao.dominio.CasamentoPossivel;
import br.com.cyberbank.importacao.dominio.ExtratoImportadoRepository;
import br.com.cyberbank.importacao.dominio.IdentidadeDeHolerite;
import br.com.cyberbank.importacao.dominio.LinhaDigitavel;
import br.com.cyberbank.importacao.dominio.OrigemDeImportacao;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeCasamento;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Component;

@Component
public class ConciliacaoDoExtrato {

    private record Documento(TipoDeDocumento fonte, String identidade) {
    }

    private final LancamentoRepository lancamentos;
    private final OrigemRepository origens;
    private final ExtratoImportadoRepository extratos;

    public ConciliacaoDoExtrato(LancamentoRepository lancamentos, OrigemRepository origens,
            ExtratoImportadoRepository extratos) {
        this.lancamentos = lancamentos;
        this.origens = origens;
        this.extratos = extratos;
    }

    public List<CasamentoPossivel> possiveis(Long ambienteId, Long contaId, LocalDate de,
            LocalDate ate) {

        List<Lancamento> daConta = lancamentos.listarDaContaPorEfeito(contaId,
                        de.minusDays(CasamentoPossivel.MAIOR_TOLERANCIA),
                        ate.plusDays(CasamentoPossivel.MAIOR_TOLERANCIA)).stream()
                .filter(lancamento -> !lancamento.doCiclo())
                .toList();
        List<Long> ids = daConta.stream().map(Lancamento::id).toList();
        Set<Long> vinculados = extratos.lancamentosVinculados(ambienteId, ids);
        Map<Long, Documento> documentos = new HashMap<>();
        for (OrigemDeImportacao origem : origens.documentosDosLancamentos(ambienteId, ids)) {
            if (origem.fonte() != TipoDeDocumento.OFX_CARTAO) {
                documentos.put(origem.lancamentoId(),
                        new Documento(origem.fonte(), origem.documento()));
            }
        }

        List<CasamentoPossivel> possiveis = new ArrayList<>();
        Map<Documento, List<Lancamento>> porDocumento = new LinkedHashMap<>();
        Map<Long, List<Lancamento>> porFatura = new LinkedHashMap<>();
        Map<Long, Long> faturasPagas = lancamentos.faturaPagaPorTransferencia(daConta.stream()
                .map(Lancamento::transferenciaId)
                .filter(Objects::nonNull)
                .toList());
        for (Lancamento lancamento : daConta) {
            if (vinculados.contains(lancamento.id())) {
                continue;
            }
            Documento documento = documentos.get(lancamento.id());
            Long faturaPaga = lancamento.transferenciaId() == null
                    ? null
                    : faturasPagas.get(lancamento.transferenciaId());
            if (documento != null) {
                porDocumento.computeIfAbsent(documento, novo -> new ArrayList<>())
                        .add(lancamento);
            } else if (faturaPaga != null) {
                porFatura.computeIfAbsent(faturaPaga, nova -> new ArrayList<>())
                        .add(lancamento);
            } else {
                possiveis.add(casamento(TipoDeCasamento.LANCAMENTO, List.of(lancamento)));
            }
        }

        porFatura.values().forEach(pagamentos -> {
            pagamentos.forEach(pagamento -> possiveis.add(
                    casamento(TipoDeCasamento.PAGAMENTO_DE_FATURA, List.of(pagamento))));
            if (pagamentos.size() > 1) {
                possiveis.add(casamento(TipoDeCasamento.PAGAMENTO_DE_FATURA, pagamentos));
            }
        });
        porDocumento.forEach((documento, doDocumento) ->
                possiveis.add(casamentoDe(documento, doDocumento)));
        return List.copyOf(possiveis);
    }

    private static CasamentoPossivel casamentoDe(Documento documento,
            List<Lancamento> doDocumento) {

        CasamentoPossivel somado = casamento(TipoDeCasamento.LANCAMENTO, doDocumento);
        if (documento.fonte() == TipoDeDocumento.HOLERITE) {
            IdentidadeDeHolerite holerite = IdentidadeDeHolerite.de(documento.identidade());
            return new CasamentoPossivel(TipoDeCasamento.HOLERITE, somado.lancamentoIds(),
                    holerite.dataPagamento(), holerite.liquidoCentavos(),
                    somado.lancadoCentavos(), somado.descricao());
        }
        LinhaDigitavel boleto = new LinhaDigitavel(documento.identidade());
        return new CasamentoPossivel(TipoDeCasamento.BOLETO, somado.lancamentoIds(),
                boleto.vencimento(somado.data()), -boleto.valorCentavos(),
                somado.lancadoCentavos(), somado.descricao());
    }

    private static CasamentoPossivel casamento(TipoDeCasamento tipo, List<Lancamento> grupo) {
        long soma = grupo.stream().mapToLong(Lancamento::valorComSinal).sum();
        Lancamento primeiro = grupo.getFirst();
        return new CasamentoPossivel(tipo, grupo.stream().map(Lancamento::id).toList(),
                primeiro.dataEfeito(), soma, soma, primeiro.descricao());
    }
}
