package br.com.cyberbank.importacao.aplicacao;

import java.time.LocalDate;
import java.util.Optional;

import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Component;

@Component
public class AberturaPeloExtrato {

    public record Proposta(LocalDate diaAtual, long saldoAtualCentavos, LocalDate dia,
                           long saldoCentavos) {
    }

    private final ContaRepository contas;
    private final LancamentoRepository lancamentos;

    public AberturaPeloExtrato(ContaRepository contas, LancamentoRepository lancamentos) {
        this.contas = contas;
        this.lancamentos = lancamentos;
    }

    public Optional<Proposta> propor(Long ambienteId, Long contaId, LocalDate inicio,
            Long saldoInicialCentavos) {

        if (saldoInicialCentavos == null
                || contas.buscarDoAmbiente(contaId, ambienteId).isEmpty()) {
            return Optional.empty();
        }
        LocalDate vespera = inicio.minusDays(1);
        Optional<Lancamento> atual = lancamentos.buscarAberturaDaConta(contaId);
        long saldoNaVespera = lancamentos.saldoRealizadoDaConta(contaId, vespera);

        if (atual.isEmpty()) {
            return saldoInicialCentavos == 0
                    || lancamentos.contaTemLancamentoAntesDe(contaId, inicio)
                    ? Optional.empty()
                    : Optional.of(new Proposta(null, 0, vespera, saldoInicialCentavos));
        }

        Lancamento abertura = atual.get();
        if (abertura.dataEfeito().isBefore(vespera)) {
            return Optional.empty();
        }
        long semAbertura = abertura.dataEfeito().isAfter(vespera)
                ? saldoNaVespera
                : saldoNaVespera - abertura.valorComSinal();
        long nova = saldoInicialCentavos - semAbertura;
        if (abertura.dataEfeito().equals(vespera) && abertura.valorComSinal() == nova) {
            return Optional.empty();
        }
        return Optional.of(new Proposta(abertura.dataEfeito(), abertura.valorComSinal(), vespera,
                nova));
    }
}
