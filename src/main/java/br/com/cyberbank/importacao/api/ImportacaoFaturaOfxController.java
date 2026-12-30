package br.com.cyberbank.importacao.api;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.aplicacao.ClassificarLinhasDeFaturaOfxUseCase;
import br.com.cyberbank.importacao.aplicacao.FaturaParaImportar;
import br.com.cyberbank.importacao.aplicacao.LancarItensDeFaturaOfxUseCase;
import br.com.cyberbank.importacao.aplicacao.LeituraDeFaturaOfx;
import br.com.cyberbank.importacao.aplicacao.LerFaturaOfxUseCase;
import br.com.cyberbank.importacao.dominio.ConferenciaDaFatura;
import br.com.cyberbank.importacao.dominio.EstadoDoItemOfx;
import br.com.cyberbank.importacao.dominio.LoteDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.PerfilDeOfx;
import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/importacoes/faturas-ofx")
public class ImportacaoFaturaOfxController {

    public record LeituraResponse(Long documentoId, Long contaId, PerfilDeOfx perfil, PeriodoResponse periodo,
            ConferenciaResponse conferencia, YearMonth faturaSugerida,
            List<FaturaResponse> faturas, List<PagamentoResponse> pagamentos,
            List<ItemResponse> itens, List<LinhaResolvidaResponse> resolvidas) {
    }

    public record PeriodoResponse(LocalDate de, LocalDate ate) {
    }

    public record ConferenciaResponse(ConferenciaDaFatura.Situacao situacao,
            ConferenciaDaFatura.Por por, long somaLida, Long total) {
    }

    public record FaturaResponse(YearMonth competencia, Long faturaId, String status,
            LocalDate dataFechamento, LocalDate dataVencimento) {
    }

    public record PagamentoResponse(LocalDate data, String descricao, long valor) {
    }

    public record ItemResponse(String chave, LocalDate data, String descricao, long valor,
            EstadoDoItemOfx estado, Long lancamentoId, ParcelaResponse parcela,
            RascunhoResponse rascunho, Long categoriaDoParcelamento) {
    }

    public record RascunhoResponse(String chave, Long categoriaId, boolean ignorada,
            String descricao, boolean lancarComoNovo) {
    }

    public record RascunhosResponse(List<RascunhoResponse> itens) {
    }

    public record RascunhoRequest(Long contaId, List<String> chaves, String acao,
            Long categoriaId, String descricao) {
    }

    public record ParcelaResponse(int numero, int de, String compra, String textoBase) {
    }

    public record LancamentosRequest(Long contaId, Long meioId, YearMonth competencia,
            PagamentoRequest pagamento, List<ItemRequest> itens, List<String> ignorados) {
    }

    public record PagamentoRequest(Long contaId, LocalDate data) {
    }

    public record ItemRequest(String chave, LocalDate data, String descricao, Long valor,
            ParcelaRequest parcela, Long casarCom, Long categoriaId) {
    }

    public record ParcelaRequest(Integer numero, Integer de, String compra) {
    }

    public record LancamentosResponse(Long faturaId, boolean faturaCriada,
            List<LancarItensDeFaturaOfxUseCase.ItemLancado> itens, List<String> ignorados,
            LancarItensDeFaturaOfxUseCase.PagamentoFeito pagamento) {
    }

    private final LerFaturaOfxUseCase ler;
    private final LancarItensDeFaturaOfxUseCase lancar;
    private final ClassificarLinhasDeFaturaOfxUseCase classificar;

    public ImportacaoFaturaOfxController(LerFaturaOfxUseCase ler,
            LancarItensDeFaturaOfxUseCase lancar, ClassificarLinhasDeFaturaOfxUseCase classificar) {
        this.ler = ler;
        this.lancar = lancar;
        this.classificar = classificar;
    }

    @PostMapping("/leituras")
    public LeituraResponse ler(@PathVariable Long ambienteId,
            @RequestPart(required = false) MultipartFile arquivo,
            @RequestParam(required = false) Long contaId,
            @RequestParam(required = false) String perfil,
            @RequestParam(required = false) Long totalDaFatura) {
        return paraResposta(ler.executar(ambienteId, contaId, perfilDe(perfil), totalDaFatura,
                bytesDe(arquivo)));
    }

    @GetMapping("/leituras/{documentoId}")
    public LeituraResponse reabrir(@PathVariable Long ambienteId,
            @PathVariable Long documentoId) {
        return paraResposta(ler.reabrir(ambienteId, documentoId));
    }

    private static LeituraResponse paraResposta(LeituraDeFaturaOfx leitura) {
        ConferenciaDaFatura conferencia = leitura.lida().conferencia();

        return new LeituraResponse(leitura.documentoId(), leitura.contaId(),
                leitura.lida().perfil(),
                new PeriodoResponse(leitura.lida().de(), leitura.lida().ate()),
                new ConferenciaResponse(conferencia.situacao(), conferencia.por(),
                        conferencia.somaLidaCentavos(), conferencia.totalCentavos()),
                leitura.faturaSugerida(),
                leitura.faturas().stream().map(ImportacaoFaturaOfxController::paraResposta)
                        .toList(),
                leitura.lida().pagamentos().stream()
                        .map(pagamento -> new PagamentoResponse(pagamento.data(),
                                pagamento.descricao(), pagamento.valorCentavos()))
                        .toList(),
                leitura.itens().stream()
                        .map(item -> new ItemResponse(item.linha().chave(), item.linha().data(),
                                item.linha().descricao(), item.linha().valorCentavos(),
                                item.estado(), item.lancamentoId(),
                                item.linha().ehParcela()
                                        ? new ParcelaResponse(item.linha().parcela().numero(),
                                                item.linha().parcela().de(), item.linha().compra(),
                                                item.linha().parcela().textoBase())
                                        : null,
                                paraResposta(leitura.rascunhoDe(item.linha().chave())),
                                item.categoriaDoParcelamento()))
                        .toList(),
                LinhaResolvidaResponse.de(leitura.resolvidas()));
    }

    @PutMapping("/rascunho")
    public RascunhosResponse classificar(@PathVariable Long ambienteId,
            @RequestBody RascunhoRequest requisicao) {
        return new RascunhosResponse(classificar.executar(ambienteId, requisicao.contaId(),
                        requisicao.chaves(), acaoDe(requisicao.acao()), requisicao.categoriaId(),
                        requisicao.descricao())
                .stream()
                .map(ImportacaoFaturaOfxController::paraResposta)
                .toList());
    }

    @PostMapping("/lancamentos")
    public ResponseEntity<LancamentosResponse> lancar(@PathVariable Long ambienteId,
            @RequestBody LancamentosRequest requisicao) {

        PagamentoRequest pagamento = requisicao.pagamento();
        LoteDeFaturaOfx lote = LoteDeFaturaOfx.de(requisicao.contaId(), requisicao.meioId(),
                requisicao.competencia(),
                pagamento == null ? null : new LoteDeFaturaOfx.Pagamento(pagamento.contaId(),
                        pagamento.data()),
                requisicao.itens() == null ? null : requisicao.itens().stream()
                        .map(ImportacaoFaturaOfxController::paraItem)
                        .toList(),
                requisicao.ignorados());

        LancarItensDeFaturaOfxUseCase.LoteLancado lancado =
                lancar.executar(ambienteId, ContextoDaRequisicao.usuarioId(), lote);

        return ResponseEntity
                .created(URI.create("/api/v1/ambientes/" + ambienteId + "/lancamentos"))
                .body(new LancamentosResponse(lancado.faturaId(), lancado.faturaCriada(),
                        lancado.itens(), lancado.ignorados(), lancado.pagamento()));
    }

    private static LoteDeFaturaOfx.Item paraItem(ItemRequest item) {
        if (item == null) {
            return new LoteDeFaturaOfx.Item(null, null, null, 0, null, null, null, null, null);
        }
        ParcelaRequest parcela = item.parcela();
        return new LoteDeFaturaOfx.Item(item.chave(), item.data(), item.descricao(),
                item.valor() == null ? 0 : item.valor(),
                parcela == null ? null : parcela.numero(),
                parcela == null ? null : parcela.de(),
                parcela == null ? null : parcela.compra(),
                item.casarCom(), item.categoriaId());
    }

    private static RascunhoResponse paraResposta(RascunhoDeFaturaOfx rascunho) {
        return new RascunhoResponse(rascunho.chave(), rascunho.categoriaId(), rascunho.ignorada(),
                rascunho.descricao(), rascunho.lancarComoNovo());
    }

    private static RascunhoDeFaturaOfx.Acao acaoDe(String acao) {
        if (acao == null || acao.isBlank()) {
            return null;
        }
        try {
            return RascunhoDeFaturaOfx.Acao.valueOf(acao);
        } catch (IllegalArgumentException foraDaLista) {
            throw new RegraDeDominioException(CodigoDeErro.CORPO_INVALIDO);
        }
    }

    private static FaturaResponse paraResposta(FaturaParaImportar fatura) {
        return new FaturaResponse(fatura.competencia(), fatura.faturaId(), fatura.status(),
                fatura.dataFechamento(), fatura.dataVencimento());
    }

    private static PerfilDeOfx perfilDe(String perfil) {
        if (perfil == null || perfil.isBlank()) {
            return null;
        }
        try {
            return PerfilDeOfx.valueOf(perfil);
        } catch (IllegalArgumentException foraDaLista) {
            throw new RegraDeDominioException(CodigoDeErro.CORPO_INVALIDO);
        }
    }

    private static byte[] bytesDe(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraDeDominioException(CodigoDeErro.OFX_INVALIDO);
        }
        try {
            return arquivo.getBytes();
        } catch (IOException falhaNoUpload) {
            throw new RegraDeDominioException(CodigoDeErro.OFX_INVALIDO);
        }
    }
}
