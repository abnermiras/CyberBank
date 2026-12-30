package br.com.cyberbank.importacao.aplicacao;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.DocumentoImportadoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarDocumentosImportadosUseCase {

    private final DocumentoImportadoRepository documentos;
    private final ContaRepository contas;
    private final ConciliacaoDaFaturaOfx conciliacao;
    private final LinhasResolvidas resolvidas;

    public ListarDocumentosImportadosUseCase(DocumentoImportadoRepository documentos,
            ContaRepository contas, ConciliacaoDaFaturaOfx conciliacao,
            LinhasResolvidas resolvidas) {
        this.documentos = documentos;
        this.contas = contas;
        this.conciliacao = conciliacao;
        this.resolvidas = resolvidas;
    }

    @Transactional(readOnly = true)
    public List<DocumentoNaLista> executar(Long ambienteId) {
        Map<Long, Conta> acessiveis = contas.listarAcessiveis(ambienteId).stream()
                .collect(Collectors.toMap(Conta::id, Function.identity()));
        List<DocumentoImportado> guardados = documentos.listar(ambienteId).stream()
                .filter(documento -> acessiveis.containsKey(documento.contaId()))
                .sorted(Comparator.comparing(DocumentoImportado::ordem)
                        .thenComparing(DocumentoImportado::id).reversed())
                .toList();

        Map<Long, Map<Integer, LinhasResolvidas.Resolucao>> resolucoes = new HashMap<>();
        guardados.stream().collect(Collectors.groupingBy(DocumentoImportado::fonte))
                .forEach((fonte, daFonte) -> resolucoes.putAll(
                        resolver(ambienteId, fonte, daFonte, acessiveis)));

        return guardados.stream()
                .map(documento -> new DocumentoNaLista(documento,
                        documento.linhasQueSeResolvem().size(),
                        resolucoes.get(documento.id()).size()))
                .toList();
    }

    private Map<Long, Map<Integer, LinhasResolvidas.Resolucao>> resolver(Long ambienteId,
            TipoDeDocumento fonte, List<DocumentoImportado> daFonte, Map<Long, Conta> contas) {

        return switch (fonte) {
            case BOLETO_CONDOMINIO_NEON, HOLERITE ->
                    resolvidas.dosPdfs(ambienteId, fonte, daFonte);
            case OFX_CONTA -> resolvidas.dosExtratos(ambienteId, daFonte);
            case OFX_CARTAO -> {
                Map<Long, Map<Integer, LinhasResolvidas.Resolucao>> dasFaturas = new HashMap<>();
                daFonte.stream().collect(Collectors.groupingBy(DocumentoImportado::contaId))
                        .forEach((contaId, doCartao) -> dasFaturas.putAll(resolvidas.dasFaturas(
                                ambienteId, doCartao,
                                conciliacao.estadosDeCada(ambienteId, contas.get(contaId),
                                        doCartao.stream()
                                                .map(documento -> documento.comoFatura().itens())
                                                .toList()))));
                yield dasFaturas;
            }
        };
    }
}
