package br.com.cyberbank.importacao.aplicacao;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.cyberbank.categoria.dominio.Categoria;
import br.com.cyberbank.categoria.dominio.CategoriaRepository;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.EstadoDaLinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.EstadoDoItemOfx;
import br.com.cyberbank.importacao.dominio.ExtratoImportadoRepository;
import br.com.cyberbank.importacao.dominio.LinhaImportada;
import br.com.cyberbank.importacao.dominio.OrigemDeImportacao;
import br.com.cyberbank.importacao.dominio.OrigemRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.importacao.dominio.VinculoDaLinha;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;

import org.springframework.stereotype.Component;

@Component
public class LinhasResolvidas {

    public record Resolucao(DestinoDaLinha destino, List<Long> lancamentoIds) {

        static final Resolucao IGNORADA = new Resolucao(DestinoDaLinha.IGNORADA, List.of());

        static Resolucao com(boolean casada, List<Long> lancamentoIds) {
            return new Resolucao(casada ? DestinoDaLinha.JA_ESTAVA_NO_SISTEMA
                    : DestinoDaLinha.LANCADA, lancamentoIds);
        }
    }

    private final OrigemRepository origens;
    private final ExtratoImportadoRepository extratos;
    private final LancamentoRepository lancamentos;
    private final CategoriaRepository categorias;

    public LinhasResolvidas(OrigemRepository origens, ExtratoImportadoRepository extratos,
            LancamentoRepository lancamentos, CategoriaRepository categorias) {
        this.origens = origens;
        this.extratos = extratos;
        this.lancamentos = lancamentos;
        this.categorias = categorias;
    }

    public Map<Integer, Resolucao> doPdf(Long ambienteId, DocumentoImportado documento) {
        return dosPdfs(ambienteId, documento.fonte(), List.of(documento)).get(documento.id());
    }

    public Map<Long, Map<Integer, Resolucao>> dosPdfs(Long ambienteId, TipoDeDocumento fonte,
            List<DocumentoImportado> documentos) {

        Map<String, Map<Integer, OrigemDeImportacao>> lancadas = origens.lancadas(ambienteId, fonte,
                        documentos.stream().map(DocumentoImportado::identidade).toList()).stream()
                .collect(Collectors.groupingBy(OrigemDeImportacao::documento,
                        Collectors.toMap(OrigemDeImportacao::linha, Function.identity())));

        return porDocumento(documentos, (documento, linha) -> {
            OrigemDeImportacao origem = lancadas.getOrDefault(documento.identidade(), Map.of())
                    .get(linha.posicao());
            if (origem != null) {
                return Resolucao.com(origem.casada(), List.of(origem.lancamentoId()));
            }
            return linha.ignorada() ? Resolucao.IGNORADA : null;
        });
    }

    public Map<Integer, Resolucao> doExtrato(Long ambienteId, DocumentoImportado documento) {
        return dosExtratos(ambienteId, List.of(documento)).get(documento.id());
    }

    public Map<Long, Map<Integer, Resolucao>> dosExtratos(Long ambienteId,
            List<DocumentoImportado> documentos) {

        List<String> chaves = chavesDe(documentos);
        Map<String, EstadoDaLinhaDeExtrato> estados = extratos.estados(ambienteId, chaves);
        Map<String, List<VinculoDaLinha>> vinculos = extratos.vinculos(ambienteId, chaves).stream()
                .collect(Collectors.groupingBy(VinculoDaLinha::chave));

        return porDocumento(documentos, (documento, linha) -> {
            EstadoDaLinhaDeExtrato estado = estados.getOrDefault(linha.chave(),
                    EstadoDaLinhaDeExtrato.ABERTA);
            return switch (estado) {
                case ABERTA -> null;
                case IGNORADA -> Resolucao.IGNORADA;
                case JA_IMPORTADA -> {
                    List<VinculoDaLinha> daLinha = vinculos.getOrDefault(linha.chave(), List.of());
                    yield Resolucao.com(daLinha.stream().anyMatch(VinculoDaLinha::casada),
                            daLinha.stream().map(VinculoDaLinha::lancamentoId).toList());
                }
            };
        });
    }

    public Map<Integer, Resolucao> daFatura(Long ambienteId, DocumentoImportado documento,
            List<ItemDaFaturaOfx> estados) {
        return dasFaturas(ambienteId, List.of(documento), List.of(estados)).get(documento.id());
    }

    public Map<Long, Map<Integer, Resolucao>> dasFaturas(Long ambienteId,
            List<DocumentoImportado> documentos, List<List<ItemDaFaturaOfx>> estados) {

        Map<String, OrigemDeImportacao> lancadas = origens.lancadas(ambienteId,
                        TipoDeDocumento.OFX_CARTAO, chavesDe(documentos)).stream()
                .collect(Collectors.toMap(OrigemDeImportacao::documento, Function.identity()));
        Map<Long, Map<String, EstadoDoItemOfx>> estadoPorChave = new HashMap<>();
        for (int i = 0; i < documentos.size(); i++) {
            estadoPorChave.put(documentos.get(i).id(), estados.get(i).stream()
                    .collect(Collectors.toMap(item -> item.linha().chave(),
                            ItemDaFaturaOfx::estado)));
        }

        return porDocumento(documentos, (documento, linha) ->
                switch (estadoPorChave.get(documento.id()).get(linha.chave())) {
                    case IGNORADO -> Resolucao.IGNORADA;
                    case JA_IMPORTADO -> {
                        OrigemDeImportacao origem = lancadas.get(linha.chave());
                        yield origem == null
                                ? Resolucao.com(true, List.of())
                                : Resolucao.com(origem.casada(), List.of(origem.lancamentoId()));
                    }
                    case NOVO, LANCADO_A_MAO, PARCELA_EXISTENTE, PARCELA_NOVA,
                            PARCELA_ANTERIOR -> null;
                });
    }

    public List<LinhaResolvida> detalhar(Long ambienteId, DocumentoImportado documento,
            Map<Integer, Resolucao> resolucoes) {

        List<Long> ids = resolucoes.values().stream()
                .map(Resolucao::lancamentoIds)
                .flatMap(Collection::stream)
                .toList();
        Map<Long, Lancamento> porId = lancamentos.listarPorIds(ids, ambienteId).stream()
                .collect(Collectors.toMap(Lancamento::id, Function.identity()));
        Map<Long, String> nomes = categorias.listarDoAmbiente(ambienteId).stream()
                .collect(Collectors.toMap(Categoria::id, Categoria::nome));

        List<LinhaResolvida> resolvidas = new ArrayList<>();
        for (LinhaImportada linha : documento.linhasQueSeResolvem()) {
            Resolucao resolucao = resolucoes.get(linha.posicao());
            if (resolucao == null) {
                continue;
            }
            List<Lancamento> daLinha = resolucao.lancamentoIds().stream()
                    .filter(porId::containsKey)
                    .map(porId::get)
                    .toList();
            boolean transferida = resolucao.destino() == DestinoDaLinha.LANCADA
                    && daLinha.stream().anyMatch(feito -> feito.transferenciaId() != null);
            resolvidas.add(new LinhaResolvida(linha,
                    transferida ? DestinoDaLinha.TRANSFERENCIA : resolucao.destino(),
                    daLinha.stream()
                            .map(feito -> new LinhaResolvida.LancamentoDaLinha(feito.id(),
                                    feito.descricao(), feito.categoriaId(),
                                    feito.categoriaId() == null ? null
                                            : nomes.get(feito.categoriaId()),
                                    feito.sentido(), feito.valorCentavos()))
                            .toList()));
        }
        return List.copyOf(resolvidas);
    }

    private interface Regra {
        Resolucao de(DocumentoImportado documento, LinhaImportada linha);
    }

    private static Map<Long, Map<Integer, Resolucao>> porDocumento(
            List<DocumentoImportado> documentos, Regra regra) {
        Map<Long, Map<Integer, Resolucao>> resultado = new HashMap<>();
        for (DocumentoImportado documento : documentos) {
            Map<Integer, Resolucao> doDocumento = new HashMap<>();
            for (LinhaImportada linha : documento.linhasQueSeResolvem()) {
                Resolucao resolucao = regra.de(documento, linha);
                if (resolucao != null) {
                    doDocumento.put(linha.posicao(), resolucao);
                }
            }
            resultado.put(documento.id(), doDocumento);
        }
        return resultado;
    }

    private static List<String> chavesDe(List<DocumentoImportado> documentos) {
        return documentos.stream().map(DocumentoImportado::chaves).flatMap(List::stream)
                .distinct().toList();
    }
}
