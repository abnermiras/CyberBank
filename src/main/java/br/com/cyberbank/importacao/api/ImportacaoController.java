package br.com.cyberbank.importacao.api;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.aplicacao.LancarItensUseCase;
import br.com.cyberbank.importacao.aplicacao.LeituraDeDocumento;
import br.com.cyberbank.importacao.aplicacao.LerDocumentoUseCase;
import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.LoteParaLancar;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.Situacao;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/importacoes")
public class ImportacaoController {

    public record LeituraResponse(
            Long documentoId,
            TipoDeDocumento tipo,
            Long contaId,
            String documento,
            String competencia,
            LocalDate vencimento,
            long valor,
            long valorJaLancado,
            List<ItemResponse> itens,
            List<LinhaResolvidaResponse> resolvidas) {
    }

    public record ItemResponse(int linha, String grupo, String descricao, long valor) {
    }

    public record LancamentosRequest(TipoDeDocumento tipo, Long meioId,
            List<ItemRequest> itens) {
    }

    public record ItemRequest(String documento, Integer linha, String descricao, Long valor,
            Long categoriaId) {
    }

    public record LancamentosResponse(List<ItemLancadoResponse> itens) {
    }

    public record ItemLancadoResponse(String documento, int linha, Long lancamentoId,
            Sentido sentido, long valor, LocalDate dataEvento, Situacao situacao) {
    }

    private final LerDocumentoUseCase lerDocumento;
    private final LancarItensUseCase lancarItens;

    public ImportacaoController(LerDocumentoUseCase lerDocumento,
            LancarItensUseCase lancarItens) {
        this.lerDocumento = lerDocumento;
        this.lancarItens = lancarItens;
    }

    @PostMapping("/leituras")
    public LeituraResponse ler(@PathVariable Long ambienteId,
            @RequestParam(required = false) TipoDeDocumento tipo,
            @RequestParam(required = false) Long contaId,
            @RequestPart(required = false) MultipartFile arquivo) {
        return paraResposta(lerDocumento.executar(ambienteId, tipo, contaId, bytesDe(arquivo)));
    }

    @GetMapping("/leituras/{documentoId}")
    public LeituraResponse reabrir(@PathVariable Long ambienteId,
            @PathVariable Long documentoId) {
        return paraResposta(lerDocumento.reabrir(ambienteId, documentoId));
    }

    private static LeituraResponse paraResposta(LeituraDeDocumento leitura) {
        DocumentoLido lido = leitura.documento();

        return new LeituraResponse(leitura.documentoId(), lido.tipo(), leitura.contaId(),
                lido.identidade(), lido.competencia(), lido.vencimento(), lido.valorCentavos(),
                leitura.valorJaLancado(),
                leitura.itensParaDecidir().stream()
                        .map(item -> new ItemResponse(item.linha(), item.grupo(),
                                item.descricao(), item.valorCentavos()))
                        .toList(),
                LinhaResolvidaResponse.de(leitura.resolvidas()));
    }

    @PostMapping("/lancamentos")
    public ResponseEntity<LancamentosResponse> lancar(@PathVariable Long ambienteId,
            @RequestBody LancamentosRequest requisicao) {

        LoteParaLancar lote = LoteParaLancar.de(requisicao.tipo(), requisicao.meioId(),
                requisicao.itens() == null ? null : requisicao.itens().stream()
                        .map(item -> item == null ? null
                                : new LoteParaLancar.LinhaInformada(item.documento(),
                                        item.linha(), item.descricao(), item.valor(),
                                        item.categoriaId()))
                        .toList());

        List<LancarItensUseCase.ItemLancado> lancados =
                lancarItens.executar(ambienteId, ContextoDaRequisicao.usuarioId(), lote);

        return ResponseEntity
                .created(URI.create("/api/v1/ambientes/" + ambienteId + "/lancamentos"))
                .body(new LancamentosResponse(lancados.stream()
                        .map(item -> new ItemLancadoResponse(item.documento(), item.linha(),
                                item.lancamento().id(), item.lancamento().sentido(),
                                item.lancamento().valorCentavos(),
                                item.lancamento().dataEvento(), item.lancamento().situacao()))
                        .toList()));
    }

    private static byte[] bytesDe(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraDeDominioException(CodigoDeErro.ARQUIVO_INVALIDO);
        }
        try {
            return arquivo.getBytes();
        } catch (IOException falhaNoUpload) {
            throw new RegraDeDominioException(CodigoDeErro.ARQUIVO_INVALIDO);
        }
    }
}
