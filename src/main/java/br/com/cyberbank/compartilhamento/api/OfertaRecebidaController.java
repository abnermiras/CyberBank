package br.com.cyberbank.compartilhamento.api;

import java.time.Instant;
import java.util.List;

import br.com.cyberbank.compartilhamento.api.CompartilhamentoController.CompartilhamentoRequest;
import br.com.cyberbank.compartilhamento.api.CompartilhamentoController.CompartilhamentoResponse;
import br.com.cyberbank.compartilhamento.aplicacao.AceitarOfertaDeCartaoUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.ListarOfertasRecebidasUseCase;
import br.com.cyberbank.compartilhamento.aplicacao.OfertaRecebida;
import br.com.cyberbank.compartilhamento.aplicacao.RecusarOfertaDeCartaoUseCase;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.comum.contexto.ContextoDaRequisicao;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ofertas-de-cartao")
public class OfertaRecebidaController {

    public record OfertaRecebidaResponse(Long id, String cartao, Long ambienteOrigemId,
            String ambienteOrigemNome, String oferecidaPor, Instant criadaEm) {

        static OfertaRecebidaResponse de(OfertaRecebida recebida) {
            return new OfertaRecebidaResponse(recebida.oferta().id(), recebida.oferta().cartao(),
                    recebida.oferta().ambienteOrigemId(), recebida.ambienteOrigemNome(),
                    recebida.oferecidaPorNome(), recebida.oferta().criadaEm());
        }
    }

    public record OfertasRecebidasResponse(List<OfertaRecebidaResponse> itens) {
    }

    private final ListarOfertasRecebidasUseCase listar;
    private final AceitarOfertaDeCartaoUseCase aceitar;
    private final RecusarOfertaDeCartaoUseCase recusar;

    public OfertaRecebidaController(ListarOfertasRecebidasUseCase listar,
            AceitarOfertaDeCartaoUseCase aceitar, RecusarOfertaDeCartaoUseCase recusar) {
        this.listar = listar;
        this.aceitar = aceitar;
        this.recusar = recusar;
    }

    @GetMapping
    public OfertasRecebidasResponse listar() {
        return new OfertasRecebidasResponse(listar.executar(ContextoDaRequisicao.usuarioId())
                .stream()
                .map(OfertaRecebidaResponse::de)
                .toList());
    }

    @PostMapping("/{ofertaId}/aceite")
    public CompartilhamentoResponse aceitar(@PathVariable Long ofertaId,
            @RequestBody CompartilhamentoRequest requisicao) {
        Compartilhamento criado = aceitar.executar(ContextoDaRequisicao.usuarioId(), ofertaId,
                requisicao.ambienteDestinoId());
        return new CompartilhamentoResponse(criado.ambienteDestinoId(), null, null,
                criado.criadoEm());
    }

    @PostMapping("/{ofertaId}/recusa")
    public ResponseEntity<Void> recusar(@PathVariable Long ofertaId) {
        recusar.executar(ContextoDaRequisicao.usuarioId(), ofertaId);
        return ResponseEntity.noContent().build();
    }
}
