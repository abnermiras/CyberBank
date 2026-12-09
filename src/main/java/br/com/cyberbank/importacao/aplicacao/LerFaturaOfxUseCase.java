package br.com.cyberbank.importacao.aplicacao;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.FaturaOfxLida;
import br.com.cyberbank.importacao.dominio.LinhaDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.OfxGateway;
import br.com.cyberbank.importacao.dominio.PerfilDeOfx;
import br.com.cyberbank.importacao.dominio.RascunhoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerFaturaOfxUseCase {

    private final OfxGateway ofx;
    private final ContaRepository contas;
    private final ConciliacaoDaFaturaOfx conciliacao;
    private final RascunhoRepository rascunhos;

    public LerFaturaOfxUseCase(OfxGateway ofx, ContaRepository contas,
            ConciliacaoDaFaturaOfx conciliacao, RascunhoRepository rascunhos) {
        this.ofx = ofx;
        this.contas = contas;
        this.conciliacao = conciliacao;
        this.rascunhos = rascunhos;
    }

    @Transactional(readOnly = true)
    public LeituraDeFaturaOfx executar(Long ambienteId, Long contaId, PerfilDeOfx perfil,
            Long totalInformado, byte[] arquivo) {

        if (contaId == null || perfil == null) {
            throw new ValidacaoException(List.of(new ErroDeValidacao(
                    contaId == null ? "contaId" : "perfil", "OBRIGATORIO",
                    "Escolha o cartão e o banco.")));
        }
        Conta cartao = cartaoDoAmbiente(contas, ambienteId, contaId);

        FaturaOfxLida lida = FaturaOfxLida.de(ofx.ler(arquivo), perfil, cartao.id(),
                totalInformado);
        if (!lida.conferencia().conferida()) {
            return new LeituraDeFaturaOfx(cartao.id(), lida, null, List.of(), List.of(),
                    Map.of());
        }

        List<FaturaParaImportar> faturas = conciliacao.faturasDoCartao(cartao);
        YearMonth sugerida = conciliacao.sugerir(cartao, faturas, lida.itens(), lida.ate());
        return new LeituraDeFaturaOfx(cartao.id(), lida, sugerida, faturas,
                conciliacao.estados(ambienteId, cartao, lida.itens()),
                rascunhos.buscar(ambienteId,
                        lida.itens().stream().map(LinhaDeFaturaOfx::chave).toList()));
    }

    static Conta cartaoDoAmbiente(ContaRepository contas, Long ambienteId, Long contaId) {
        Conta conta = contas.buscarAcessivel(contaId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (!conta.ehContratoDeCartao()) {
            throw new RegraDeDominioException(CodigoDeErro.CONTA_NAO_E_CARTAO);
        }
        return conta;
    }
}
