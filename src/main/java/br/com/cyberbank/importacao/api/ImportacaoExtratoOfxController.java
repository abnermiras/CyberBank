package br.com.cyberbank.importacao.api;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.aplicacao.AberturaPeloExtrato;
import br.com.cyberbank.importacao.aplicacao.ClassificarLinhasDeExtratoUseCase;
import br.com.cyberbank.importacao.aplicacao.EfetivarExtratoUseCase;
import br.com.cyberbank.importacao.aplicacao.LeituraDeExtrato;
import br.com.cyberbank.importacao.aplicacao.LerExtratoOfxUseCase;
import br.com.cyberbank.importacao.aplicacao.LinhaDoExtratoLida;
import br.com.cyberbank.importacao.dominio.CasamentoPossivel;
import br.com.cyberbank.importacao.dominio.DecisaoDoExtrato;
import br.com.cyberbank.importacao.dominio.EstadoDaLinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.LoteDeExtrato;
import br.com.cyberbank.importacao.dominio.PerfilDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;
import br.com.cyberbank.importacao.dominio.TipoDeCasamento;
import br.com.cyberbank.importacao.dominio.TipoDeLinhaDeExtrato;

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
@RequestMapping("/api/v1/ambientes/{ambienteId}/importacoes/extratos-ofx")
public class ImportacaoExtratoOfxController {

    public record LeituraResponse(Long documentoId, Long contaId, PerfilDeExtrato perfil,
            PeriodoResponse periodo,
            SaldosResponse saldos, AberturaResponse abertura, long rendimentoFora,
            List<ItemResponse> itens, List<LinhaResolvidaResponse> resolvidas) {
    }

    public record PeriodoResponse(LocalDate de, LocalDate ate) {
    }

    public record SaldosResponse(Long inicialDoBanco, Long finalDoBanco, long inicialDoSistema,
            long finalDoSistema) {
    }

    public record AberturaResponse(LocalDate diaAtual, long saldoAtual, LocalDate dia,
            long saldo) {
    }

    public record ItemResponse(String chave, LocalDate data, String descricao, long valor,
            TipoDeLinhaDeExtrato tipo, EstadoDaLinhaDeExtrato estado, Long meioId,
            CasamentoResponse casamento, RascunhoResponse rascunho) {
    }

    public record CasamentoResponse(TipoDeCasamento tipo, List<Long> lancamentoIds, LocalDate data,
            long valor, long lancado, String descricao) {
    }

    public record RascunhoResponse(String chave, DecisaoDoExtrato decisao, Long categoriaId,
            Long outraContaId, String descricao) {
    }

    public record RascunhosResponse(List<RascunhoResponse> itens) {
    }

    public record RascunhoRequest(Long contaId, List<String> chaves, String acao,
            Long categoriaId, Long outraContaId, String descricao) {
    }

    public record EfetivacaoRequest(Long contaId, LocalDate de, LocalDate ate, Long saldoInicial,
            boolean redefinirAbertura, List<ItemRequest> itens, List<String> ignoradas) {
    }

    public record ItemRequest(String chave, LocalDate data, String descricao, Long valor,
            TipoDeLinhaDeExtrato tipo, DecisaoDoExtrato decisao, Long categoriaId, Long meioId,
            Long outraContaId, List<Long> lancamentoIds) {
    }

    public record EfetivacaoResponse(List<EfetivarExtratoUseCase.LinhaEfetivada> itens,
            List<String> ignoradas, boolean aberturaRedefinida, long saldoDoSistema) {
    }

    private final LerExtratoOfxUseCase ler;
    private final ClassificarLinhasDeExtratoUseCase classificar;
    private final EfetivarExtratoUseCase efetivar;

    public ImportacaoExtratoOfxController(LerExtratoOfxUseCase ler,
            ClassificarLinhasDeExtratoUseCase classificar, EfetivarExtratoUseCase efetivar) {
        this.ler = ler;
        this.classificar = classificar;
        this.efetivar = efetivar;
    }

    @PostMapping("/leituras")
    public LeituraResponse ler(@PathVariable Long ambienteId,
            @RequestPart(required = false) MultipartFile arquivo,
            @RequestParam(required = false) Long contaId,
            @RequestParam(required = false) String perfil) {
        return paraResposta(ler.executar(ambienteId, contaId,
                valorDe(PerfilDeExtrato.class, perfil), bytesDe(arquivo)));
    }

    @GetMapping("/leituras/{documentoId}")
    public LeituraResponse reabrir(@PathVariable Long ambienteId,
            @PathVariable Long documentoId) {
        return paraResposta(ler.reabrir(ambienteId, documentoId));
    }

    private static LeituraResponse paraResposta(LeituraDeExtrato leitura) {
        AberturaPeloExtrato.Proposta abertura = leitura.abertura();

        return new LeituraResponse(leitura.documentoId(), leitura.contaId(),
                leitura.lido().perfil(),
                new PeriodoResponse(leitura.lido().de(), leitura.lido().ate()),
                new SaldosResponse(leitura.lido().saldoInicialCentavos(),
                        leitura.lido().saldoFinalCentavos(),
                        leitura.saldoDoSistemaAntesCentavos(), leitura.saldoDoSistemaCentavos()),
                abertura == null ? null : new AberturaResponse(abertura.diaAtual(),
                        abertura.saldoAtualCentavos(), abertura.dia(), abertura.saldoCentavos()),
                leitura.lido().rendimentoForaCentavos(),
                leitura.linhas().stream().map(ImportacaoExtratoOfxController::paraResposta)
                        .toList(),
                LinhaResolvidaResponse.de(leitura.resolvidas()));
    }

    @PutMapping("/rascunho")
    public RascunhosResponse classificar(@PathVariable Long ambienteId,
            @RequestBody RascunhoRequest requisicao) {
        return new RascunhosResponse(classificar.executar(ambienteId, requisicao.contaId(),
                        requisicao.chaves(),
                        valorDe(RascunhoDeExtrato.Acao.class, requisicao.acao()),
                        requisicao.categoriaId(), requisicao.outraContaId(),
                        requisicao.descricao())
                .stream()
                .map(ImportacaoExtratoOfxController::paraResposta)
                .toList());
    }

    @PostMapping("/lancamentos")
    public ResponseEntity<EfetivacaoResponse> efetivar(@PathVariable Long ambienteId,
            @RequestBody EfetivacaoRequest requisicao) {

        LoteDeExtrato lote = LoteDeExtrato.de(requisicao.contaId(), requisicao.de(),
                requisicao.ate(), requisicao.saldoInicial(), requisicao.redefinirAbertura(),
                requisicao.itens() == null ? null : requisicao.itens().stream()
                        .map(ImportacaoExtratoOfxController::paraItem)
                        .toList(),
                requisicao.ignoradas());

        EfetivarExtratoUseCase.ExtratoEfetivado feito =
                efetivar.executar(ambienteId, ContextoDaRequisicao.usuarioId(), lote);

        return ResponseEntity
                .created(URI.create("/api/v1/ambientes/" + ambienteId + "/lancamentos"))
                .body(new EfetivacaoResponse(feito.itens(), feito.ignoradas(),
                        feito.aberturaRedefinida(), feito.saldoDoSistemaCentavos()));
    }

    private static LoteDeExtrato.Item paraItem(ItemRequest item) {
        if (item == null) {
            return new LoteDeExtrato.Item(null, null, null, 0, null, null, null, null, null, null);
        }
        return new LoteDeExtrato.Item(item.chave(), item.data(), item.descricao(),
                item.valor() == null ? 0 : item.valor(), item.tipo(), item.decisao(),
                item.categoriaId(), item.meioId(), item.outraContaId(), item.lancamentoIds());
    }

    private static ItemResponse paraResposta(LinhaDoExtratoLida lida) {
        return new ItemResponse(lida.linha().chave(), lida.linha().data(),
                lida.linha().descricao(), lida.linha().valorCentavos(), lida.linha().tipo(),
                lida.estado(), lida.meioId(), paraResposta(lida.casamento()),
                paraResposta(lida.rascunho()));
    }

    private static CasamentoResponse paraResposta(CasamentoPossivel casamento) {
        return casamento == null ? null : new CasamentoResponse(casamento.tipo(),
                casamento.lancamentoIds(), casamento.data(), casamento.valorCentavos(),
                casamento.lancadoCentavos(), casamento.descricao());
    }

    private static RascunhoResponse paraResposta(RascunhoDeExtrato rascunho) {
        return new RascunhoResponse(rascunho.chave(), rascunho.decisao(), rascunho.categoriaId(),
                rascunho.outraContaId(), rascunho.descricao());
    }

    private static <E extends Enum<E>> E valorDe(Class<E> tipo, String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(tipo, texto);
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
