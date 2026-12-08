package br.com.cyberbank.importacao.dominio;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public enum PerfilDeOfx {

    NUBANK(
            List.of(Pattern.compile("^pagamento recebido$")),
            List.of(Pattern.compile("^(.*?)\\s*-\\s*Parcela\\s+(\\d{1,2})/(\\d{1,2})\\s*$",
                    Pattern.CASE_INSENSITIVE)),
            false),

    GENERICO(
            List.of(Pattern.compile("^(pagamento|pagto|pgto|pag fatura|pagamento de fatura)\\b")),
            List.of(Pattern.compile(
                    "^(.*?)[\\s\\-]*(?:parcela|parc\\.?)\\s*0?(\\d{1,2})\\s*/\\s*0?(\\d{1,2})\\s*$",
                    Pattern.CASE_INSENSITIVE),
                    Pattern.compile("^(.*?\\S)[\\s\\-]+0?(\\d{1,2})/0?(\\d{1,2})\\s*$")),
            true);

    private final List<Pattern> pagamentos;
    private final List<Pattern> parcelas;
    private final boolean acertaOSinalPeloTipo;

    PerfilDeOfx(List<Pattern> pagamentos, List<Pattern> parcelas, boolean acertaOSinalPeloTipo) {
        this.pagamentos = pagamentos;
        this.parcelas = parcelas;
        this.acertaOSinalPeloTipo = acertaOSinalPeloTipo;
    }

    public boolean ehPagamento(String descricao, long valorCentavos) {
        if (valorCentavos <= 0) {
            return false;
        }
        String normalizada = TextoNormalizado.de(descricao);
        return pagamentos.stream().anyMatch(padrao -> padrao.matcher(normalizada).find());
    }

    public Optional<ParcelaLida> parcelaEm(String descricao) {
        for (Pattern padrao : parcelas) {
            Matcher achado = padrao.matcher(descricao);
            if (!achado.matches()) {
                continue;
            }
            int numero = Integer.parseInt(achado.group(2));
            int de = Integer.parseInt(achado.group(3));
            String textoBase = achado.group(1).replaceAll("[\\s\\-]+$", "").trim();
            if (de >= 2 && numero >= 1 && numero <= de && !textoBase.isEmpty()) {
                return Optional.of(new ParcelaLida(numero, de, textoBase));
            }
        }
        return Optional.empty();
    }

    public boolean inverteOSinal(List<TransacaoOfx> transacoes) {
        if (!acertaOSinalPeloTipo) {
            return false;
        }
        long debitos = transacoes.stream().filter(TransacaoOfx::debito).count();
        long debitosPositivos = transacoes.stream()
                .filter(transacao -> transacao.debito() && transacao.valorCentavos() > 0)
                .count();
        return debitos > 0 && debitosPositivos * 2 > debitos;
    }
}
