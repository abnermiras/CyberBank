package br.com.cyberbank.compartilhamento.api;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import br.com.cyberbank.compartilhamento.api.CompartilhamentoController.CompartilhamentoRequest;
import br.com.cyberbank.compartilhamento.api.CompartilhamentoController.CompartilhamentoResponse;
import br.com.cyberbank.compartilhamento.api.CompartilhamentoController.ListaResponse;
import br.com.cyberbank.compartilhamento.aplicacao.CancelarOfertaDeCartaoUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.CompartilharCartaoUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.ListarCompartilhamentosUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.ListarOfertasDoCartaoUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.OferecerCartaoUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.RevogarCompartilhamentoUseCase;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.compartilhamento.dominio.OfertaDeCartao;
import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ambientes/{ambienteId}/meios-de-pagamento/{meioId}")
public class CompartilhamentoDeCartaoController {

    public record OfertaRequest(String email) {
    }

    public record OfertaResponse(Long id, String email, Instant criadaEm) {

        static OfertaResponse de(OfertaDeCartao oferta) {
            return new OfertaResponse(oferta.id(), oferta.email(), oferta.criadaEm());
        }
    }

    public record OfertasResponse(List<OfertaResponse> itens) {
    }

    private final CompartilharCartaoUseCase compartilhar;
    private final ListarCompartilhamentosUseCase listar;
    private final RevogarCompartilhamentoUseCase revogar;
    private final OferecerCartaoUseCase oferecer;
    private final ListarOfertasDoCartaoUseCase listarOfertas;
    private final CancelarOfertaDeCartaoUseCase cancelarOferta;

    public CompartilhamentoDeCartaoController(CompartilharCartaoUseCase compartilhar,
            ListarCompartilhamentosUseCase listar, RevogarCompartilhamentoUseCase revogar,
            OferecerCartaoUseCase oferecer, ListarOfertasDoCartaoUseCase listarOfertas,
            CancelarOfertaDeCartaoUseCase cancelarOferta) {
        this.compartilhar = compartilhar;
        this.listar = listar;
        this.revogar = revogar;
        this.oferecer = oferecer;
        this.listarOfertas = listarOfertas;
        this.cancelarOferta = cancelarOferta;
    }

    @GetMapping("/compartilhamentos")
    public ListaResponse listar(@PathVariable Long ambienteId, @PathVariable Long meioId) {
        return new ListaResponse(listar.doCartao(ambienteId, meioId).stream()
                .map(CompartilhamentoResponse::de)
                .toList());
    }

    @PostMapping("/compartilhamentos")
    public ResponseEntity<CompartilhamentoResponse> compartilhar(@PathVariable Long ambienteId,
            @PathVariable Long meioId, @RequestBody CompartilhamentoRequest requisicao) {

        Compartilhamento criado = compartilhar.executar(ContextoDaRequisicao.usuarioId(),
                ambienteId, meioId, requisicao.ambienteDestinoId());

        return ResponseEntity
                .created(URI.create("/api/v1/ambientes/" + ambienteId + "/meios-de-pagamento/"
                        + meioId + "/compartilhamentos"))
                .body(new CompartilhamentoResponse(criado.ambienteDestinoId(), null, null,
                        criado.criadoEm()));
    }

    @DeleteMapping("/compartilhamentos/{ambienteDestinoId}")
    public ResponseEntity<Void> revogar(@PathVariable Long ambienteId, @PathVariable Long meioId,
            @PathVariable Long ambienteDestinoId) {
        revogar.doCartao(ContextoDaRequisicao.usuarioId(), ambienteId, meioId, ambienteDestinoId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/ofertas")
    public OfertasResponse listarOfertas(@PathVariable Long ambienteId,
            @PathVariable Long meioId) {
        return new OfertasResponse(
                listarOfertas.executar(ContextoDaRequisicao.usuarioId(), ambienteId, meioId)
                        .stream()
                        .map(OfertaResponse::de)
                        .toList());
    }

    @PostMapping("/ofertas")
    public ResponseEntity<OfertaResponse> oferecer(@PathVariable Long ambienteId,
            @PathVariable Long meioId, @RequestBody OfertaRequest requisicao) {
        OfertaDeCartao criada = oferecer.executar(ContextoDaRequisicao.usuarioId(), ambienteId,
                meioId, requisicao.email());
        return ResponseEntity
                .created(URI.create("/api/v1/ambientes/" + ambienteId + "/meios-de-pagamento/"
                        + meioId + "/ofertas/" + criada.id()))
                .body(OfertaResponse.de(criada));
    }

    @DeleteMapping("/ofertas/{ofertaId}")
    public ResponseEntity<Void> cancelarOferta(@PathVariable Long ambienteId,
            @PathVariable Long meioId, @PathVariable Long ofertaId) {
        cancelarOferta.executar(ContextoDaRequisicao.usuarioId(), ambienteId, meioId, ofertaId);
        return ResponseEntity.noContent().build();
    }
}
