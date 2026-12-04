package br.com.cyberbank.importacao.persistencia;

import java.util.ArrayList;
import java.util.List;

public final class BoletoFicticio {

    public static final String LINHA_DIGITAVEL =
            "23791.23454  67890.123457  67890.123457  5  13000000058000";

    private List<String> descricoes = new ArrayList<>(List.of(
            "Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0",
            "Condomínio 12/2025",
            "Fundo de reserva 12/2025",
            "Tx.Leitura 12/2025",
            "Água 7,0000m³ (Leit.200,0000-207,0000)"));
    private List<String> valores = new ArrayList<>(List.of(
            "80,00", "400,00", "20,00", "8,00", "72,00"));
    private String totalDoQuadro = "580,00";
    private List<String> segundaCopia;
    private String valorDoCabecalho = "580,00";
    private String valorDoDocumento = "580,00";
    private String linhaDigitavel = LINHA_DIGITAVEL;
    private boolean comMarca = true;
    private boolean comQuadro = true;
    private boolean comFimDoQuadro = true;
    private List<String> depoisDoQuadro = List.of();

    public static BoletoFicticio padrao() {
        return new BoletoFicticio();
    }

    public BoletoFicticio comLinhas(List<String> descricoes, List<String> valores, String total) {
        this.descricoes = new ArrayList<>(descricoes);
        this.valores = new ArrayList<>(valores);
        this.totalDoQuadro = total;
        return this;
    }

    public BoletoFicticio comSegundaCopia(List<String> segundaCopia) {
        this.segundaCopia = segundaCopia;
        return this;
    }

    public BoletoFicticio semSegundaCopia() {
        this.segundaCopia = List.of();
        return this;
    }

    public BoletoFicticio comValorDoCabecalho(String valor) {
        this.valorDoCabecalho = valor;
        return this;
    }

    public BoletoFicticio comValorDoDocumento(String valor) {
        this.valorDoDocumento = valor;
        return this;
    }

    public BoletoFicticio comLinhaDigitavel(String linha) {
        this.linhaDigitavel = linha;
        return this;
    }

    public BoletoFicticio semMarca() {
        this.comMarca = false;
        return this;
    }

    public BoletoFicticio semQuadro() {
        this.comQuadro = false;
        return this;
    }

    public BoletoFicticio semFimDoQuadro() {
        this.comFimDoQuadro = false;
        return this;
    }

    public BoletoFicticio comBlocoDepoisDoQuadro(List<String> bloco) {
        this.depoisDoQuadro = bloco;
        return this;
    }

    public List<String> linhas() {
        List<String> linhas = new ArrayList<>();
        linhas.add("COND. FICTICIO Recibo do Pagador Beneficiário");
        linhas.add("12 2025 " + valorDoCabecalho + " 19/12/25Nosso Numero 09/00000000001-0");
        linhas.add("INTERNET");
        linhas.add("Usuário: FICTICIO");
        linhas.add("Senha: 0000");
        if (comQuadro) {
            linhas.add("COMPOSIÇÃO DO BOLETO");
            linhas.addAll(descricoes);
            linhas.addAll(valores);
            linhas.add(totalDoQuadro);
            if (segundaCopia == null) {
                linhas.addAll(valores);
                linhas.add(totalDoQuadro);
            } else {
                linhas.addAll(segundaCopia);
            }
            if (comFimDoQuadro) {
                linhas.add("TOTAL");
            }
        }
        linhas.addAll(depoisDoQuadro);
        linhas.add("HISTÓRICO DE CONSUMO");
        linhas.add("BRADESCO S/A 237-2 " + linhaDigitavel);
        linhas.add("x9 R$ " + valorDoDocumento + "(=) Valor do Documento");
        linhas.add(comMarca
                ? "Pagador FULANO FICTICIO 12 2025 00000001 PCompetência Nº Neon"
                : "Pagador FULANO FICTICIO 12 2025 00000001 PCompetência");
        return linhas;
    }
}
