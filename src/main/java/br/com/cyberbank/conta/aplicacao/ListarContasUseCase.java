package br.com.cyberbank.conta.aplicacao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.compartilhamento.dominio.CompartilhamentoRepository;
import br.com.cyberbank.comum.tempo.DiaLocal;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.lancamento.dominio.JanelaDoPrevisto;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.SaldoDeConta;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarContasUseCase {

    private final ContaRepository contas;
    private final LancamentoRepository lancamentos;
    private final AmbienteRepository ambientes;
    private final CompartilhamentoRepository compartilhamentos;
    private final MeioRepository meios;
    private final UsuarioRepository usuarios;
    private final DiaLocal diaLocal;

    public ListarContasUseCase(ContaRepository contas, LancamentoRepository lancamentos,
            AmbienteRepository ambientes, CompartilhamentoRepository compartilhamentos,
            MeioRepository meios, UsuarioRepository usuarios, DiaLocal diaLocal) {
        this.contas = contas;
        this.lancamentos = lancamentos;
        this.ambientes = ambientes;
        this.compartilhamentos = compartilhamentos;
        this.meios = meios;
        this.usuarios = usuarios;
        this.diaLocal = diaLocal;
    }

    public JanelaDoPrevisto horizonte() {
        return JanelaDoPrevisto.doMesCorrente(diaLocal.hoje());
    }

    @Transactional(readOnly = true)
    public List<ContaComSaldo> executar(Long ambienteId, boolean inativas) {
        LocalDate hoje = diaLocal.hoje();

        List<Conta> acessiveis = contas.listarAcessiveis(ambienteId).stream()
                .filter(conta -> inativas || !conta.inativa())
                .toList();

        Map<Long, Compartilhamento> contasInteiras = new HashMap<>();
        Map<Long, List<Compartilhamento>> cartoesPorContrato = new HashMap<>();
        for (Compartilhamento recebido : compartilhamentos.listarRecebidos(ambienteId)) {
            if (!recebido.ehDeCartao()) {
                contasInteiras.put(recebido.contaId(), recebido);
                continue;
            }
            meios.buscarAcessivel(recebido.meioId(), ambienteId).ifPresent(cartao ->
                    cartoesPorContrato.computeIfAbsent(cartao.contaId(), conta -> new ArrayList<>())
                            .add(recebido));
        }

        List<Long> inteiras = new ArrayList<>();
        List<Long> soAParte = new ArrayList<>();
        separarPorAlcance(acessiveis, ambienteId, contasInteiras.keySet(), inteiras, soAParte);

        Map<Long, Long> saldos = saldosRealizados(ambienteId, inteiras, soAParte, hoje);
        Map<Long, Long> previstos = porConta(lancamentos.previstoDasContas(inteiras, horizonte()));
        previstos.putAll(porConta(
                lancamentos.previstoDoAmbienteNasContas(ambienteId, soAParte, horizonte())));
        Map<Long, String> nomesDasOrigens = new HashMap<>();

        return acessiveis.stream()
                .map(conta -> new ContaComSaldo(conta,
                        saldos.getOrDefault(conta.id(), 0L),
                        previstos.getOrDefault(conta.id(), 0L),
                        compartilhadaDe(conta, ambienteId, nomesDasOrigens,
                                contasInteiras.get(conta.id()),
                                cartoesPorContrato.getOrDefault(conta.id(), List.of()))))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> saldosRealizadosEm(Long ambienteId, List<Conta> acessiveis,
            LocalDate dia) {
        Set<Long> contasInteiras = compartilhamentos.listarRecebidos(ambienteId).stream()
                .filter(recebido -> !recebido.ehDeCartao())
                .map(Compartilhamento::contaId)
                .collect(Collectors.toSet());
        List<Long> inteiras = new ArrayList<>();
        List<Long> soAParte = new ArrayList<>();
        separarPorAlcance(acessiveis, ambienteId, contasInteiras, inteiras, soAParte);
        return saldosRealizados(ambienteId, inteiras, soAParte, dia);
    }

    private static void separarPorAlcance(List<Conta> acessiveis, Long ambienteId,
            Set<Long> contasInteiras, List<Long> inteiras, List<Long> soAParte) {
        for (Conta conta : acessiveis) {
            boolean deUmCartaoEmprestado = !conta.ambienteId().equals(ambienteId)
                    && !contasInteiras.contains(conta.id());
            (deUmCartaoEmprestado ? soAParte : inteiras).add(conta.id());
        }
    }

    private Map<Long, Long> saldosRealizados(Long ambienteId, List<Long> inteiras,
            List<Long> soAParte, LocalDate dia) {
        Map<Long, Long> saldos = porConta(lancamentos.saldoRealizadoDasContas(inteiras, dia));
        saldos.putAll(porConta(
                lancamentos.saldoRealizadoDoAmbienteNasContas(ambienteId, soAParte, dia)));
        return saldos;
    }

    private ContaComSaldo.CompartilhadaDe compartilhadaDe(Conta conta, Long ambienteId,
            Map<Long, String> nomesDasOrigens, Compartilhamento inteira,
            List<Compartilhamento> cartoes) {
        if (conta.ambienteId().equals(ambienteId)) {
            return null;
        }
        String nome = nomesDasOrigens.computeIfAbsent(conta.ambienteId(),
                origem -> ambientes.buscar(origem).map(Ambiente::nome).orElse(""));
        Compartilhamento vinculo = inteira != null ? inteira
                : cartoes.isEmpty() ? null : cartoes.getFirst();
        Long emprestadaPorId = vinculo == null ? null : vinculo.emprestadoPor();
        String emprestadaPor = emprestadaPorId == null ? null
                : usuarios.buscarPorId(emprestadaPorId).map(Usuario::nome).orElse(null);
        return new ContaComSaldo.CompartilhadaDe(conta.ambienteId(), nome, emprestadaPorId,
                emprestadaPor,
                inteira != null ? null : cartoes.stream().map(Compartilhamento::meioId).toList());
    }

    private static Map<Long, Long> porConta(List<SaldoDeConta> saldos) {
        return saldos.stream()
                .collect(Collectors.toMap(SaldoDeConta::contaId, SaldoDeConta::saldoCentavos));
    }
}
