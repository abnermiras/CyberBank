package br.com.cyberbank.lancamento.aplicacao;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.lancamento.aplicacao.ExtratoLido.AutorDoLancamento;
import br.com.cyberbank.lancamento.dominio.Cursor;
import br.com.cyberbank.lancamento.dominio.FiltroDeExtrato;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Pagina;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarExtratoUseCase {

    public static final int LIMITE_PADRAO = 50;
    public static final int LIMITE_MAXIMO = 200;

    private final LancamentoRepository lancamentos;
    private final ContaRepository contas;
    private final AmbienteRepository ambientes;
    private final UsuarioRepository usuarios;
    private final CategoriasDoRelatorio categoriasDoRelatorio;
    private final FaturaRepository faturas;

    public ListarExtratoUseCase(LancamentoRepository lancamentos, ContaRepository contas,
            AmbienteRepository ambientes, UsuarioRepository usuarios,
            CategoriasDoRelatorio categoriasDoRelatorio, FaturaRepository faturas) {
        this.lancamentos = lancamentos;
        this.contas = contas;
        this.ambientes = ambientes;
        this.usuarios = usuarios;
        this.categoriasDoRelatorio = categoriasDoRelatorio;
        this.faturas = faturas;
    }

    public record Pedido(Long contaId, boolean somentePendentes, Long categoriaId,
                         YearMonth de, YearMonth ate) {
    }

    @Transactional(readOnly = true)
    public ExtratoLido executar(Long ambienteId, Pedido pedido, String cursorRecebido,
            Integer limiteRecebido) {
        Long contaId = pedido.contaId();

        int limite = limiteRecebido == null
                ? LIMITE_PADRAO
                : Math.clamp(limiteRecebido, 1, LIMITE_MAXIMO);

        if (contaId != null && contas.buscarAcessivel(contaId, ambienteId).isEmpty()) {
            return new ExtratoLido(Pagina.de(List.of(), limite), Map.of(), Map.of());
        }

        Pagina pagina = lancamentos.listarDoAmbiente(ambienteId,
                new FiltroDeExtrato(contaId, pedido.somentePendentes(),
                        categoriasDaRaiz(ambienteId, pedido.categoriaId()),
                        periodo(pedido.de(), pedido.ate())),
                Cursor.decodificar(cursorRecebido),
                limite);

        return new ExtratoLido(pagina, nomesDosAmbientesDeFora(pagina.itens(), ambienteId),
                autores(pagina.itens()));
    }

    private Set<Long> categoriasDaRaiz(Long ambienteId, Long categoriaId) {
        if (categoriaId == null) {
            return null;
        }
        return categoriasDoRelatorio.doAmbiente(ambienteId).values().stream()
                .filter(categoria -> categoria.id().equals(categoriaId)
                        || categoria.raizId().equals(categoriaId))
                .map(categoria -> categoria.id())
                .collect(Collectors.toSet());
    }

    private FiltroDeExtrato.Periodo periodo(YearMonth de, YearMonth ate) {
        if (de == null) {
            return null;
        }
        return new FiltroDeExtrato.Periodo(de.atDay(1), ate.atEndOfMonth(),
                faturas.competenciasVisiveisEntre(de, ate).keySet());
    }

    private Map<Long, AutorDoLancamento> autores(List<Lancamento> itens) {
        Map<Long, AutorDoLancamento> autores = new HashMap<>();
        for (Lancamento lancamento : itens) {
            autores.computeIfAbsent(lancamento.autorId(), autorId -> usuarios.buscarPorId(autorId)
                    .map(usuario -> new AutorDoLancamento(usuario.nome(), usuario.avatar()))
                    .orElse(null));
        }
        return autores;
    }

    private Map<Long, String> nomesDosAmbientesDeFora(List<Lancamento> itens, Long ambienteId) {
        Map<Long, String> nomes = new HashMap<>();
        for (Lancamento lancamento : itens) {
            Long origem = lancamento.ambienteId();
            if (!origem.equals(ambienteId) && !nomes.containsKey(origem)) {
                nomes.put(origem, ambientes.buscar(origem).map(Ambiente::nome).orElse(""));
            }
        }
        return nomes;
    }
}
