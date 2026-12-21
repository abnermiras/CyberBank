package br.com.cyberbank.importacao.api;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.aplicacao.LancarItensDeHoleriteUseCase;
import br.com.cyberbank.importacao.aplicacao.LancarItensUseCase;
import br.com.cyberbank.importacao.aplicacao.LeituraDeHolerite;
import br.com.cyberbank.importacao.aplicacao.LerHoleriteUseCase;
import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.LoteDeHolerite;
import br.com.cyberbank.importacao.dominio.SentidoEscolhido;
import br.com.cyberbank.lancamento.dominio.Sentido;
import br.com.cyberbank.lancamento.dominio.Situacao;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/importacoes/holerites")
public class ImportacaoHoleriteController {

    public record LeituraResponse(
            String documento,
            String referencia,
            LocalDate dataPagamento,
            long totalVencimentos,
            long totalDescontos,
            long liquido,
            long valorJaLancado,
            List<ItemResponse> itens) {
    }

    public record ItemResponse(int linha, String codigo, String descricao, long valor) {
    }

    public record LancamentosRequest(List<ItemRequest> itens) {
    }

    public record ItemRequest(String documento, Integer linha, String descricao, Long valor,
            SentidoEscolhido sentido, Long categoriaId, Long meioId) {
    }

    public record LancamentosResponse(List<ItemLancadoResponse> itens) {
    }

    public record ItemLancadoResponse(String documento, int linha, Long lancamentoId, Sentido sentido, long valor,
            LocalDate dataEvento, Situacao situacao) {
    }

    private final LerHoleriteUseCase lerHolerite;
    private final LancarItensDeHoleriteUseCase lancarItens;

    public ImportacaoHoleriteController(LerHoleriteUseCase lerHolerite,
            LancarItensDeHoleriteUseCase lancarItens) {
        this.lerHolerite = lerHolerite;
        this.lancarItens = lancarItens;
    }

    @PostMapping("/leituras")
    public LeituraResponse ler(@PathVariable Long ambienteId,
            @RequestPart(required = false) MultipartFile arquivo) {

        LeituraDeHolerite leitura = lerHolerite.executar(ambienteId, bytesDe(arquivo));
        HoleriteLido lido = leitura.holerite();

        return new LeituraResponse(lido.identidade().digitos(),
                String.format("%02d/%d", lido.referencia().getMonthValue(),
                        lido.referencia().getYear()),
                lido.dataPagamento(), lido.totalVencimentos(), lido.totalDescontos(),
                lido.liquido(), leitura.valorJaLancado(),
                leitura.itensParaDecidir().stream()
                        .map(item -> new ItemResponse(item.linha(), item.codigo(), item.descricao(),
                                item.valorCentavos()))
                        .toList());
    }

    @PostMapping("/lancamentos")
    public ResponseEntity<LancamentosResponse> lancar(@PathVariable Long ambienteId,
            @RequestBody LancamentosRequest requisicao) {

        LoteDeHolerite lote = LoteDeHolerite.de(
                requisicao.itens() == null ? null : requisicao.itens().stream()
                        .map(item -> item == null ? null
                                : new LoteDeHolerite.LinhaInformada(item.documento(),
                                        item.linha(), item.descricao(), item.valor(),
                                        item.sentido(), item.categoriaId(), item.meioId()))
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
