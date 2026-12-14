package br.com.cyberbank.importacao.aplicacao;

import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;

final class OutraConta {

    private OutraConta() {
    }

    static void exigir(ContaRepository contas, Long ambienteId, Long contaId, Long outraContaId) {
        if (contaId.equals(outraContaId)) {
            throw new RegraDeDominioException(CodigoDeErro.TRANSFERENCIA_MESMA_CONTA);
        }
        Conta outra = contas.buscarAcessivel(outraContaId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (outra.ehContratoDeCartao()) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("outraContaId",
                    "NAO_SE_APLICA", "Cartão se paga pela fatura, não por transferência.")));
        }
        outra.exigirAtivaParaLancar();
        outra.exigirTransferivel();
    }
}
