package br.com.cyberbank.importacao.dominio;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public enum PerfilDeExtrato {

    NUBANK {
        @Override
        public String descricaoLimpa(String descricao) {
            Matcher achado = MOVIMENTO_DO_NUBANK.matcher(descricao);
            if (!achado.matches()) {
                return cortada(descricao);
            }
            String nome = achado.group(1);
            Matcher comDocumento = NOME_E_DOCUMENTO.matcher(nome);
            if (comDocumento.matches()) {
                nome = comDocumento.group(1);
            }
            nome = nome.replaceAll("\\s*\\(Transferência (?:enviada|recebida)\\)$", "").trim();
            return cortada(nome.isEmpty() ? descricao : nome);
        }
    },

    GENERICO {
        @Override
        public String descricaoLimpa(String descricao) {
            return cortada(descricao);
        }
    };

    private static final Pattern MOVIMENTO_DO_NUBANK = Pattern.compile(
            "^(?:Transferência (?:enviada|recebida)(?: pelo Pix)?|Pagamento de boleto efetuado"
                    + "|Débito em conta)\\s+-\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NOME_E_DOCUMENTO = Pattern.compile(
            "^(.+?)\\s+-\\s+(?:[•*\\d]{3}\\.\\d{3}\\.\\d{3}-[•*\\d]{2}"
                    + "|\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2})(?:\\s.*)?$");
    private static final Pattern FATURA = Pattern.compile(
            "^(?:pagamento|pagto|pgto|pag)\\.? (?:de |da )?(?:fatura|cartao)\\b");
    private static final int TAMANHO_DA_DESCRICAO = 200;

    public abstract String descricaoLimpa(String descricao);

    public boolean ehPagamentoDeFatura(String descricao, long valorCentavos) {
        return valorCentavos < 0 && FATURA.matcher(TextoNormalizado.de(descricao)).find();
    }

    public MeioDoExtrato meioDe(String descricao) {
        String texto = TextoNormalizado.de(descricao);
        if (texto.matches(".*\\bpix\\b.*")) {
            return MeioDoExtrato.PIX;
        }
        if (texto.matches(".*\\b(boleto|pagamento de titulo|pagto titulo)\\b.*")) {
            return MeioDoExtrato.BOLETO;
        }
        if (texto.matches("^(debito|compra)\\b.*")) {
            return MeioDoExtrato.DEBITO;
        }
        if (texto.matches("^(transferencia|ted|doc|transf)\\b.*")) {
            return MeioDoExtrato.TED;
        }
        return null;
    }

    public boolean corrigeODebitoPositivo(List<TransacaoOfx> transacoes) {
        if (this == NUBANK) {
            return false;
        }
        long debitos = transacoes.stream().filter(TransacaoOfx::debito).count();
        long positivos = transacoes.stream()
                .filter(transacao -> transacao.debito() && transacao.valorCentavos() > 0)
                .count();
        return debitos > 0 && positivos == debitos;
    }

    private static String cortada(String descricao) {
        return descricao.length() <= TAMANHO_DA_DESCRICAO
                ? descricao
                : descricao.substring(0, TAMANHO_DA_DESCRICAO).trim();
    }
}
