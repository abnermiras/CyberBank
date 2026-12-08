package br.com.cyberbank.fatura.aplicacao;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.categoria.dominio.Categoria;
import br.com.cyberbank.categoria.dominio.CategoriaRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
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
public class VerLancamentosDaFaturaUseCase {

    private static final String AMBIENTE_SEM_NOME = "outro ambiente";

    private final FaturaRepository faturas;
    private final LancamentoRepository lancamentos;
    private final MeioRepository meios;
    private final CategoriaRepository categorias;
    private final AmbienteRepository ambientes;
    private final ParcelamentoRepository parcelamentos;

    public VerLancamentosDaFaturaUseCase(FaturaRepository faturas,
            LancamentoRepository lancamentos, MeioRepository meios,
            CategoriaRepository categorias, AmbienteRepository ambientes,
            ParcelamentoRepository parcelamentos) {
        this.faturas = faturas;
        this.lancamentos = lancamentos;
        this.meios = meios;
        this.categorias = categorias;
        this.ambientes = ambientes;
        this.parcelamentos = parcelamentos;
    }

    @Transactional(readOnly = true)
    public LancamentosDaFatura executar(Long ambienteId, Long faturaId) {
        Fatura fatura = faturas.buscarAcessivel(faturaId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        List<Lancamento> daFatura = lancamentos.listarDaFatura(faturaId);
        Map<Long, String> nomeDaCategoria = nomesDasCategorias(ambienteId);
        Map<Long, int[]> posicaoDaParcela = posicoesDasParcelas(daFatura);
        Map<Long, String> nomeDoAmbiente = new HashMap<>();

        List<Meio> doContrato = meios.listarAcessiveis(ambienteId).stream()
                .filter(meio -> meio.contaId().equals(fatura.contaId()))
                .toList();

        Map<Long, List<LancamentosDaFatura.LancamentoDaFatura>> porCartao = new LinkedHashMap<>();
        Map<Long, Long> totalPorCartao = new HashMap<>();
        Map<Long, String> nomeDoCartao = new HashMap<>();
        for (Meio cartao : doContrato) {
            porCartao.put(cartao.id(), new ArrayList<>());
            totalPorCartao.put(cartao.id(), 0L);
            nomeDoCartao.put(cartao.id(), cartao.nome());
        }

        Map<Long, Long> totalPorAmbiente = new LinkedHashMap<>();
        totalPorAmbiente.put(fatura.ambienteId(), 0L);

        LancamentosDaFatura.LancamentoDaFatura saldoAnterior = null;
        LancamentosDaFatura.LancamentoDaFatura rolado = null;
        long total = 0;

        for (Lancamento lancamento : daFatura) {
            String deOutroAmbiente = lancamento.ambienteId().equals(ambienteId) ? null
                    : nomeDoAmbiente.computeIfAbsent(lancamento.ambienteId(), this::nomeDe);
            var linha = paraLinha(lancamento, nomeDaCategoria, posicaoDaParcela,
                    deOutroAmbiente);

            if (lancamento.rolagemDeFatura() != null) {
                if (lancamento.sentido() == Sentido.ENTRADA) {
                    rolado = linha;
                } else {
                    saldoAnterior = linha;
                    total += lancamento.valorCentavos();
                    totalPorAmbiente.merge(lancamento.ambienteId(), lancamento.valorCentavos(),
                            Long::sum);
                }
                continue;
            }

            total += -lancamento.valorComSinal();
            totalPorAmbiente.merge(lancamento.ambienteId(), -lancamento.valorComSinal(),
                    Long::sum);

            Long cartaoId = lancamento.meioId();
            porCartao.computeIfAbsent(cartaoId, qual -> new ArrayList<>()).add(linha);
            totalPorCartao.merge(cartaoId, -lancamento.valorComSinal(), Long::sum);
        }

        List<LancamentosDaFatura.CartaoComLancamentos> cartoes = porCartao.entrySet().stream()
                .filter(cartao -> !cartao.getValue().isEmpty())
                .map(cartao -> new LancamentosDaFatura.CartaoComLancamentos(cartao.getKey(),
                        nomeDoCartao.getOrDefault(cartao.getKey(), "—"),
                        totalPorCartao.getOrDefault(cartao.getKey(), 0L), cartao.getValue()))
                .toList();

        List<LancamentosDaFatura.Parte> partes = totalPorAmbiente.entrySet().stream()
                .filter(parte -> parte.getValue() != 0 || parte.getKey().equals(ambienteId))
                .map(parte -> new LancamentosDaFatura.Parte(parte.getKey(),
                        nomeDoAmbiente.computeIfAbsent(parte.getKey(), this::nomeDe),
                        parte.getKey().equals(ambienteId), parte.getValue()))
                .toList();

        return new LancamentosDaFatura(total, saldoAnterior, cartoes, rolado,
                partes.size() > 1 ? partes : List.of());
    }

    private LancamentosDaFatura.LancamentoDaFatura paraLinha(Lancamento lancamento,
            Map<Long, String> nomeDaCategoria, Map<Long, int[]> posicaoDaParcela,
            String deOutroAmbiente) {

        int[] parcela = posicaoDaParcela.get(lancamento.id());

        return new LancamentosDaFatura.LancamentoDaFatura(lancamento.id(),
                lancamento.dataEvento(), lancamento.descricao(), lancamento.sentido().name(),
                lancamento.valorCentavos(), lancamento.situacao().name(),
                deOutroAmbiente == null ? nomeDaCategoria.get(lancamento.categoriaId()) : null,
                lancamento.doCiclo(),
                parcela == null ? null : parcela[0], parcela == null ? null : parcela[1],
                deOutroAmbiente);
    }

    private String nomeDe(Long ambienteId) {
        return ambientes.buscar(ambienteId).map(Ambiente::nome).orElse(AMBIENTE_SEM_NOME);
    }

    private Map<Long, String> nomesDasCategorias(Long ambienteId) {
        Map<Long, String> nomes = new HashMap<>();
        for (Categoria categoria : categorias.listarDoAmbiente(ambienteId)) {
            nomes.put(categoria.id(), categoria.nome());
        }
        return nomes;
    }

    private Map<Long, int[]> posicoesDasParcelas(List<Lancamento> daFatura) {
        Map<Long, int[]> posicao = new HashMap<>();

        Map<Long, Long> ambienteDoParcelamento = new HashMap<>();
        for (Lancamento lancamento : daFatura) {
            if (lancamento.parcelamentoId() != null) {
                ambienteDoParcelamento.putIfAbsent(lancamento.parcelamentoId(),
                        lancamento.ambienteId());
            }
        }

        ambienteDoParcelamento.forEach((parcelamentoId, ambienteId) -> {
            List<Lancamento> irmas = lancamentos.listarDoParcelamento(parcelamentoId, ambienteId);
            Parcelamento parcelamento = parcelamentos.buscarDoAmbiente(parcelamentoId, ambienteId)
                    .orElse(null);
            int primeira = parcelamento == null ? 1 : parcelamento.primeiraParcela();
            int total = parcelamento == null ? irmas.size() : parcelamento.parcelas();
            for (int indice = 0; indice < irmas.size(); indice++) {
                posicao.put(irmas.get(indice).id(), new int[] { primeira + indice, total });
            }
        });
        return posicao;
    }
}
