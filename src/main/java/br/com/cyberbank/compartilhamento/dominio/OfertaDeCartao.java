package br.com.cyberbank.compartilhamento.dominio;

import java.time.Instant;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

public record OfertaDeCartao(
        Long id,
        Long meioId,
        Long ambienteOrigemId,
        String cartao,
        String email,
        SituacaoDaOferta situacao,
        Long oferecidaPor,
        Instant criadaEm,
        Instant respondidaEm) {

    public record Aceite(OfertaDeCartao oferta, Compartilhamento vinculo) {
    }

    public static OfertaDeCartao nova(Long meioId, boolean meioEhCartaoDeCredito, String cartao,
            Long ambienteOrigemId, boolean podeCompartilhar, String emailNormalizado,
            String emailDeQuemOferece, boolean jaHaOfertaPendente, Long usuarioId,
            Instant agora) {

        if (!podeCompartilhar) {
            throw new RegraDeDominioException(CodigoDeErro.SEM_PERMISSAO);
        }
        Compartilhamento.exigirCartaoDeCredito(meioEhCartaoDeCredito);
        if (emailNormalizado.equals(emailDeQuemOferece)) {
            throw new RegraDeDominioException(CodigoDeErro.OFERTA_PARA_SI_MESMO);
        }
        if (jaHaOfertaPendente) {
            throw new RegraDeDominioException(CodigoDeErro.OFERTA_JA_PENDENTE);
        }
        return new OfertaDeCartao(null, meioId, ambienteOrigemId, cartao, emailNormalizado,
                SituacaoDaOferta.PENDENTE, usuarioId, agora, null);
    }

    public Aceite aceitaPor(String emailDeQuemAceita, Long usuarioId, Long ambienteDestinoId,
            boolean podeAlterarODestino, boolean destinoJaRecebeuOCartao, Instant agora) {

        exigirDestinatario(emailDeQuemAceita);
        exigirPendente();
        Compartilhamento vinculo = Compartilhamento.doCartaoAceito(meioId, ambienteOrigemId,
                ambienteDestinoId, podeAlterarODestino, usuarioId, oferecidaPor, agora);
        if (destinoJaRecebeuOCartao) {
            throw new RegraDeDominioException(CodigoDeErro.COMPARTILHAMENTO_JA_EXISTE);
        }
        return new Aceite(respondida(SituacaoDaOferta.ACEITA, agora), vinculo);
    }

    public OfertaDeCartao recusadaPor(String emailDeQuemRecusa, Instant agora) {
        exigirDestinatario(emailDeQuemRecusa);
        exigirPendente();
        return respondida(SituacaoDaOferta.RECUSADA, agora);
    }

    public OfertaDeCartao canceladaPor(Long ambienteDeQuemCancela, boolean podeCompartilhar,
            Instant agora) {
        if (!ambienteOrigemId.equals(ambienteDeQuemCancela)) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
        if (!podeCompartilhar) {
            throw new RegraDeDominioException(CodigoDeErro.SEM_PERMISSAO);
        }
        exigirPendente();
        return respondida(SituacaoDaOferta.CANCELADA, agora);
    }

    public boolean pendente() {
        return situacao == SituacaoDaOferta.PENDENTE;
    }

    private void exigirDestinatario(String emailDeQuemResponde) {
        if (!email.equals(emailDeQuemResponde)) {
            throw new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO);
        }
    }

    private void exigirPendente() {
        if (!pendente()) {
            throw new RegraDeDominioException(CodigoDeErro.OFERTA_NAO_PENDENTE);
        }
    }

    private OfertaDeCartao respondida(SituacaoDaOferta nova, Instant agora) {
        return new OfertaDeCartao(id, meioId, ambienteOrigemId, cartao, email, nova,
                oferecidaPor, criadaEm, agora);
    }
}
