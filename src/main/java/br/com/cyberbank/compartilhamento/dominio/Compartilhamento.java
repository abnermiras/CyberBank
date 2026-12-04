package br.com.cyberbank.compartilhamento.dominio;

import java.time.Instant;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record Compartilhamento(
        Long id,
        Long contaId,
        Long meioId,
        Long ambienteOrigemId,
        Long ambienteDestinoId,
        Long criadoPor,
        Long emprestadoPor,
        Instant criadoEm) {

    public static Compartilhamento novo(Long contaId, boolean contaEhContratoDeCartao,
            Long ambienteOrigemId, Long ambienteDestinoId, boolean podeAlterarODestino,
            Long usuarioId, Instant agora) {

        exigirDestinoInformado(ambienteDestinoId, "Escolha o ambiente que vai receber a conta.");
        if (contaEhContratoDeCartao) {
            throw new RegraDeDominioException(CodigoDeErro.CONTA_CARTAO_NAO_SE_COMPARTILHA);
        }
        exigirDestinoValido(ambienteOrigemId, ambienteDestinoId, podeAlterarODestino);
        return new Compartilhamento(null, contaId, null, ambienteOrigemId, ambienteDestinoId,
                usuarioId, usuarioId, agora);
    }

    public static Compartilhamento deCartao(Long meioId, boolean meioEhCartaoDeCredito,
            Long ambienteOrigemId, Long ambienteDestinoId, boolean podeAlterarODestino,
            Long usuarioId, Instant agora) {

        exigirDestinoInformado(ambienteDestinoId,
                "Escolha o ambiente que vai receber o cartão.");
        exigirCartaoDeCredito(meioEhCartaoDeCredito);
        exigirDestinoValido(ambienteOrigemId, ambienteDestinoId, podeAlterarODestino);
        return new Compartilhamento(null, null, meioId, ambienteOrigemId, ambienteDestinoId,
                usuarioId, usuarioId, agora);
    }

    static Compartilhamento doCartaoAceito(Long meioId, Long ambienteOrigemId,
            Long ambienteDestinoId, boolean podeAlterarODestino, Long quemAceitou,
            Long quemOfereceu, Instant agora) {

        exigirDestinoInformado(ambienteDestinoId,
                "Escolha o ambiente que vai receber o cartão.");
        exigirDestinoValido(ambienteOrigemId, ambienteDestinoId, podeAlterarODestino);
        return new Compartilhamento(null, null, meioId, ambienteOrigemId, ambienteDestinoId,
                quemAceitou, quemOfereceu, agora);
    }

    static void exigirCartaoDeCredito(boolean meioEhCartaoDeCredito) {
        if (!meioEhCartaoDeCredito) {
            throw new RegraDeDominioException(CodigoDeErro.SO_CARTAO_SE_COMPARTILHA);
        }
    }

    public boolean ehDeCartao() {
        return meioId != null;
    }

    public boolean devolvidoPor(Long ambienteDeQuemRevoga) {
        return ambienteDestinoId.equals(ambienteDeQuemRevoga);
    }

    public void exigirRevogavelPor(Long ambienteDeQuemRevoga, boolean donoDesseAmbiente) {
        if (!ambienteOrigemId.equals(ambienteDeQuemRevoga)
                && !ambienteDestinoId.equals(ambienteDeQuemRevoga)) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
        if (!donoDesseAmbiente) {
            throw new RegraDeDominioException(CodigoDeErro.SEM_PERMISSAO);
        }
    }

    public boolean trazidoPor(Long usuarioId) {
        return criadoPor.equals(usuarioId);
    }

    private static void exigirDestinoInformado(Long ambienteDestinoId, String mensagem) {
        if (ambienteDestinoId == null) {
            throw new ValidacaoException(List.of(new ErroDeValidacao("ambienteDestinoId",
                    "OBRIGATORIO", mensagem)));
        }
    }

    private static void exigirDestinoValido(Long ambienteOrigemId, Long ambienteDestinoId,
            boolean podeAlterarODestino) {
        if (ambienteDestinoId.equals(ambienteOrigemId) || !podeAlterarODestino) {
            throw new RegraDeDominioException(CodigoDeErro.AMBIENTE_DESTINO_INVALIDO);
        }
    }
}
