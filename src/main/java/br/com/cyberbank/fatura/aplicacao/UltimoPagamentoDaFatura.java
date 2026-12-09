package br.com.cyberbank.fatura.aplicacao;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Optional;

import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Component;

@Component
public class UltimoPagamentoDaFatura {

    public record Pagamento(Long contaPagadoraId, LocalDate dia) {
    }

    private final LancamentoRepository lancamentos;

    public UltimoPagamentoDaFatura(LancamentoRepository lancamentos) {
        this.lancamentos = lancamentos;
    }

    public Optional<Pagamento> de(Long ambienteId, Long faturaId) {
        return lancamentos.listarPagamentosDaFatura(faturaId).stream()
                .filter(entrada -> ambienteId.equals(entrada.ambienteId())
                        && entrada.transferenciaId() != null)
                .max(Comparator.comparing(Lancamento::dataEvento).thenComparing(Lancamento::id))
                .flatMap(entrada -> lancamentos
                        .listarDaTransferencia(entrada.transferenciaId(), ambienteId).stream()
                        .filter(perna -> !perna.id().equals(entrada.id()))
                        .findFirst()
                        .map(saida -> new Pagamento(saida.contaId(), entrada.dataEvento())));
    }
}
