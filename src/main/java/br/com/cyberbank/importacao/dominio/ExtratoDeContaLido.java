package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

public record ExtratoDeContaLido(
        PerfilDeExtrato perfil,
        LocalDate de,
        LocalDate ate,
        Long saldoInicialCentavos,
        Long saldoFinalCentavos,
        long rendimentoForaCentavos,
        List<LinhaDeExtrato> linhas) {

    public ExtratoDeContaLido {
        linhas = List.copyOf(linhas);
    }

    public static ExtratoDeContaLido de(ExtratoOfx extrato, PerfilDeExtrato perfil, Long contaId) {
        if (extrato.deCartao()) {
            throw new RegraDeDominioException(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
        }
        if (extrato.de() == null || extrato.ate() == null || extrato.ate().isBefore(extrato.de())) {
            throw new RegraDeDominioException(CodigoDeErro.OFX_INVALIDO);
        }

        boolean corrige = perfil.corrigeODebitoPositivo(extrato.transacoes());
        List<LinhaDeExtrato> linhas = new ArrayList<>();
        Map<String, Integer> ocorrencias = new HashMap<>();
        long soma = 0;

        for (TransacaoOfx transacao : extrato.transacoes()) {
            long valor = corrige && transacao.debito()
                    ? -transacao.valorCentavos()
                    : transacao.valorCentavos();
            if (valor == 0) {
                continue;
            }
            String descricao = TextoNormalizado.semEspacoDuplicado(transacao.descricao());
            String normalizada = TextoNormalizado.de(descricao);
            int ocorrencia = ocorrencias.merge(transacao.data() + "|" + valor + "|" + normalizada,
                    1, Integer::sum);
            boolean fatura = perfil.ehPagamentoDeFatura(descricao, valor);

            linhas.add(new LinhaDeExtrato(
                    TextoNormalizado.chave("EXTRATO", contaId, transacao.data(), valor,
                            normalizada, ocorrencia),
                    transacao.data(), perfil.descricaoLimpa(descricao), valor,
                    fatura ? TipoDeLinhaDeExtrato.PAGAMENTO_DE_FATURA : TipoDeLinhaDeExtrato.COMUM,
                    fatura ? null : perfil.meioDe(descricao)));
            soma += valor;
        }

        long rendimento = extrato.rendimentoCentavos() == null ? 0 : extrato.rendimentoCentavos();
        boolean mesFechado = cobreUmMes(extrato.de(), extrato.ate());
        if (rendimento != 0 && mesFechado) {
            linhas.add(new LinhaDeExtrato(
                    TextoNormalizado.chave("RENDIMENTO", contaId, YearMonth.from(extrato.ate())),
                    extrato.ate(), "Rendimento", rendimento, TipoDeLinhaDeExtrato.RENDIMENTO,
                    null));
        }

        Long saldoFinal = extrato.ate().equals(extrato.saldoEm()) ? extrato.saldoCentavos() : null;
        return new ExtratoDeContaLido(perfil, extrato.de(), extrato.ate(),
                saldoFinal == null ? null : saldoFinal - soma - rendimento, saldoFinal,
                mesFechado ? 0 : rendimento, linhas);
    }

    private static boolean cobreUmMes(LocalDate de, LocalDate ate) {
        YearMonth mes = YearMonth.from(de);
        return mes.equals(YearMonth.from(ate)) && de.equals(mes.atDay(1))
                && ate.equals(mes.atEndOfMonth());
    }
}
