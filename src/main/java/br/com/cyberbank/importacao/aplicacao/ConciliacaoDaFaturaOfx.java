package br.com.cyberbank.importacao.aplicacao;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContratoDeCartao;
import br.com.cyberbank.fatura.dominio.CicloDaFatura;
import br.com.cyberbank.fatura.dominio.Fatura;
import br.com.cyberbank.fatura.dominio.FaturaRepository;
import br.com.cyberbank.fatura.dominio.StatusDaFatura;
import br.com.cyberbank.importacao.dominio.EstadoDoItemOfx;
import br.com.cyberbank.importacao.dominio.LinhaDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.recorrencia.dominio.Parcelamento;
import br.com.cyberbank.recorrencia.dominio.ParcelamentoRepository;

import org.springframework.stereotype.Component;

@Component
public class ConciliacaoDaFaturaOfx {

    static final int DIAS_DE_TOLERANCIA = 3;

    private final OrigemRepository origens;
    private final FaturaRepository faturas;
    private final LancamentoRepository lancamentos;
    private final ParcelamentoRepository parcelamentos;

    public ConciliacaoDaFaturaOfx(OrigemRepository origens, FaturaRepository faturas,
            LancamentoRepository lancamentos, ParcelamentoRepository parcelamentos) {
        this.origens = origens;
        this.faturas = faturas;
        this.lancamentos = lancamentos;
        this.parcelamentos = parcelamentos;
    }

    public List<FaturaParaImportar> faturasDoCartao(Conta cartao) {
        CicloDaFatura ciclo = cicloDe(cartao);
        List<FaturaParaImportar> lista = new ArrayList<>();
        YearMonth maisAntiga = null;
        for (Fatura fatura : faturas.listarDaConta(cartao.id())) {
            if (maisAntiga == null || fatura.competencia().isBefore(maisAntiga)) {
                maisAntiga = fatura.competencia();
            }
            if (fatura.status() != StatusDaFatura.FUTURA) {
                lista.add(new FaturaParaImportar(fatura.competencia(), fatura.id(),
                        fatura.status().name(), fatura.dataFechamento(), fatura.dataVencimento()));
            }
        }
        if (maisAntiga != null) {
            YearMonth anterior = maisAntiga.minusMonths(1);
            lista.add(new FaturaParaImportar(anterior, null, FaturaParaImportar.CRIAR,
                    ciclo.fechamentoDe(anterior), ciclo.vencimentoDe(anterior)));
        }
        lista.sort(Comparator.comparing(FaturaParaImportar::competencia).reversed());
        return List.copyOf(lista);
    }

    public YearMonth sugerir(Conta cartao, List<FaturaParaImportar> candidatas,
            List<LinhaDeFaturaOfx> itens, LocalDate fimDoArquivo) {

        CicloDaFatura ciclo = cicloDe(cartao);
        FaturaParaImportar melhor = null;
        long melhorContagem = -1;
        for (FaturaParaImportar fatura : candidatas) {
            LocalDate fechamentoAnterior = ciclo.fechamentoDe(fatura.competencia().minusMonths(1));
            long contagem = itens.stream()
                    .filter(item -> !item.ehParcela())
                    .filter(item -> fatura.contem(item.data(), fechamentoAnterior))
                    .count();
            if (contagem > melhorContagem || (contagem == melhorContagem
                    && maisPerto(fatura, melhor, fimDoArquivo))) {
                melhor = fatura;
                melhorContagem = contagem;
            }
        }
        return melhor == null ? null : melhor.competencia();
    }

    private static boolean maisPerto(FaturaParaImportar fatura, FaturaParaImportar atual,
            LocalDate fimDoArquivo) {
        if (fimDoArquivo == null || atual == null) {
            return false;
        }
        return Math.abs(ChronoUnit.DAYS.between(fatura.dataFechamento(), fimDoArquivo))
                < Math.abs(ChronoUnit.DAYS.between(atual.dataFechamento(), fimDoArquivo));
    }

    public List<ItemDaFaturaOfx> estados(Long ambienteId, Conta cartao,
            List<LinhaDeFaturaOfx> itens) {
        return estadosDeCada(ambienteId, cartao, List.of(itens)).getFirst();
    }

    public List<List<ItemDaFaturaOfx>> estadosDeCada(Long ambienteId, Conta cartao,
            List<List<LinhaDeFaturaOfx>> documentos) {

        List<String> chaves = documentos.stream().flatMap(List::stream)
                .map(LinhaDeFaturaOfx::chave).distinct().toList();
        Set<String> importadas = origens.documentosLancados(ambienteId,
                TipoDeDocumento.OFX_CARTAO, chaves);
        Set<String> ignoradas = origens.documentosIgnorados(ambienteId, chaves);

        List<Lancamento> doCartao = new ArrayList<>();
        for (Fatura fatura : faturas.listarDaConta(cartao.id())) {
            lancamentos.listarDaFatura(fatura.id()).stream()
                    .filter(lancamento -> ambienteId.equals(lancamento.ambienteId()))
                    .forEach(doCartao::add);
        }
        Set<Long> comOrigem = new HashSet<>(origens.lancamentosComOrigem(ambienteId,
                doCartao.stream().map(Lancamento::id).toList()));
        Map<Long, Optional<Parcelamento>> parcelamentosLidos = new HashMap<>();
        Map<Long, List<Lancamento>> parcelasLidas = new HashMap<>();

        return documentos.stream()
                .map(itens -> estadosDoDocumento(ambienteId, itens, importadas, ignoradas,
                        doCartao, comOrigem, parcelamentosLidos, parcelasLidas))
                .toList();
    }

    private List<ItemDaFaturaOfx> estadosDoDocumento(Long ambienteId,
            List<LinhaDeFaturaOfx> itens, Set<String> importadas, Set<String> ignoradas,
            List<Lancamento> doCartao, Set<Long> comOrigem,
            Map<Long, Optional<Parcelamento>> parcelamentosLidos,
            Map<Long, List<Lancamento>> parcelasLidas) {

        Set<Long> usados = new HashSet<>();
        List<ItemDaFaturaOfx> resultado = new ArrayList<>(itens.size());
        for (LinhaDeFaturaOfx item : itens) {
            ItemDaFaturaOfx estado;
            if (importadas.contains(item.chave())) {
                estado = new ItemDaFaturaOfx(item, EstadoDoItemOfx.JA_IMPORTADO, null, null);
            } else if (ignoradas.contains(item.chave())) {
                estado = new ItemDaFaturaOfx(item, EstadoDoItemOfx.IGNORADO, null, null);
            } else if (item.ehParcela()) {
                estado = estadoDaParcela(ambienteId, item, doCartao, comOrigem, usados,
                        parcelamentosLidos, parcelasLidas);
            } else {
                estado = estadoDaCompra(item, doCartao, comOrigem, usados);
            }
            if (estado.lancamentoId() != null) {
                usados.add(estado.lancamentoId());
            }
            resultado.add(estado);
        }
        return List.copyOf(resultado);
    }

    private ItemDaFaturaOfx estadoDaCompra(LinhaDeFaturaOfx item, List<Lancamento> doCartao,
            Set<Long> comOrigem, Set<Long> usados) {

        Sentido sentido = item.valorCentavos() < 0 ? Sentido.SAIDA : Sentido.ENTRADA;
        long valor = Math.abs(item.valorCentavos());
        return doCartao.stream()
                .filter(lancamento -> lancamento.parcelamentoId() == null
                        && lancamento.transferenciaId() == null
                        && lancamento.rolagemDeFatura() == null
                        && lancamento.sentido() == sentido
                        && lancamento.valorCentavos() == valor
                        && distancia(lancamento.dataEvento(), item.data()) <= DIAS_DE_TOLERANCIA
                        && !comOrigem.contains(lancamento.id())
                        && !usados.contains(lancamento.id()))
                .min(Comparator.comparingLong(
                        (Lancamento lancamento) -> distancia(lancamento.dataEvento(), item.data()))
                        .thenComparing(Lancamento::id))
                .map(lancamento -> new ItemDaFaturaOfx(item, EstadoDoItemOfx.LANCADO_A_MAO,
                        lancamento.id(), null))
                .orElse(new ItemDaFaturaOfx(item, EstadoDoItemOfx.NOVO, null, null));
    }

    private ItemDaFaturaOfx estadoDaParcela(Long ambienteId, LinhaDeFaturaOfx item,
            List<Lancamento> doCartao, Set<Long> comOrigem, Set<Long> usados,
            Map<Long, Optional<Parcelamento>> parcelamentosLidos,
            Map<Long, List<Lancamento>> parcelasLidas) {

        int numero = item.parcela().numero();
        int de = item.parcela().de();
        long valor = Math.abs(item.valorCentavos());

        Set<Long> daCompra = new LinkedHashSet<>();
        for (Long lancamentoId : origens.lancamentosDaCompra(ambienteId, item.compra())) {
            lancamentos.buscarDoAmbiente(lancamentoId, ambienteId)
                    .map(Lancamento::parcelamentoId)
                    .ifPresent(daCompra::add);
        }
        for (Long parcelamentoId : daCompra) {
            Optional<Parcelamento> parcelamento = parcelamentosLidos.computeIfAbsent(
                    parcelamentoId, id -> parcelamentos.buscarDoAmbiente(id, ambienteId));
            if (parcelamento.isEmpty() || parcelamento.get().parcelas() != de) {
                continue;
            }
            Optional<Lancamento> parcela = parcelaDeNumero(ambienteId, parcelamento.get(),
                    numero, parcelasLidas);
            if (parcela.isPresent()) {
                Lancamento existente = parcela.get();
                return comOrigem.contains(existente.id()) || usados.contains(existente.id())
                        ? new ItemDaFaturaOfx(item, EstadoDoItemOfx.JA_IMPORTADO, null, null)
                        : new ItemDaFaturaOfx(item, EstadoDoItemOfx.PARCELA_EXISTENTE,
                                existente.id(), parcelamentoId);
            }
            if (parcelamento.get().estendePara(numero)) {
                return new ItemDaFaturaOfx(item, EstadoDoItemOfx.PARCELA_ANTERIOR, null,
                        parcelamentoId, parcelamento.get().categoriaId());
            }
        }

        for (Lancamento candidata : doCartao) {
            if (candidata.parcelamentoId() == null || comOrigem.contains(candidata.id())
                    || usados.contains(candidata.id())
                    || Math.abs(candidata.valorCentavos() - valor) > de) {
                continue;
            }
            Optional<Parcelamento> parcelamento = parcelamentosLidos.computeIfAbsent(
                    candidata.parcelamentoId(), id -> parcelamentos.buscarDoAmbiente(id, ambienteId));
            if (parcelamento.isPresent() && parcelamento.get().parcelas() == de
                    && parcelaDeNumero(ambienteId, parcelamento.get(), numero, parcelasLidas)
                            .map(Lancamento::id).filter(candidata.id()::equals).isPresent()) {
                return new ItemDaFaturaOfx(item, EstadoDoItemOfx.PARCELA_EXISTENTE,
                        candidata.id(), candidata.parcelamentoId());
            }
        }
        return new ItemDaFaturaOfx(item, EstadoDoItemOfx.PARCELA_NOVA, null, null);
    }

    private Optional<Lancamento> parcelaDeNumero(Long ambienteId, Parcelamento parcelamento,
            int numero, Map<Long, List<Lancamento>> parcelasLidas) {
        List<Lancamento> irmas = parcelasLidas.computeIfAbsent(parcelamento.id(),
                id -> lancamentos.listarDoParcelamento(id, ambienteId));
        int indice = numero - parcelamento.primeiraParcela();
        return indice >= 0 && indice < irmas.size()
                ? Optional.of(irmas.get(indice))
                : Optional.empty();
    }

    private static long distancia(LocalDate um, LocalDate outro) {
        return Math.abs(ChronoUnit.DAYS.between(um, outro));
    }

    static CicloDaFatura cicloDe(Conta cartao) {
        ContratoDeCartao contrato = cartao.exigirContratoDeCartao();
        return new CicloDaFatura(contrato.diaVencimento(), contrato.diasAntesFechamento());
    }
}
