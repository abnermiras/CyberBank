package br.com.cyberbank.importacao.persistencia;

import java.util.ArrayList;
import java.util.List;

public final class HoleriteFicticio {

    private List<String> itens = new ArrayList<>(List.of(
            "0010 Salário Base 200 5.000,00",
            "2821 Adiant Quinzenal 2.000,00",
            "5500 IR Retido 300,00",
            "5560 INSS 450,00"));
    private String totais = "TOTAIS 5.000,00 2.750,00 2.250,00";
    private String referencia = "31/março/2027 000 0000 00000-0";
    private String pagamento = "31/03/2027 5.000,00/MÊS";
    private boolean comTitulo = true;
    private boolean comBase = true;

    public static HoleriteFicticio padrao() {
        return new HoleriteFicticio();
    }

    public HoleriteFicticio comItens(List<String> itens, String totais) {
        this.itens = new ArrayList<>(itens);
        this.totais = totais;
        return this;
    }

    public HoleriteFicticio comReferencia(String referencia) {
        this.referencia = referencia;
        return this;
    }

    public HoleriteFicticio comPagamento(String pagamento) {
        this.pagamento = pagamento;
        return this;
    }

    public HoleriteFicticio semTitulo() {
        this.comTitulo = false;
        return this;
    }

    public HoleriteFicticio semBase() {
        this.comBase = false;
        return this;
    }

    public List<String> linhas() {
        List<String> linhas = new ArrayList<>();
        if (comTitulo) {
            linhas.add("Demonstrativo de Pagamento");
        }
        linhas.addAll(List.of(
                "EMPRESA CNPJ",
                "ESTAB CR FUNÇÃO DEP FILH",
                "NOME MATRÍCULA",
                "REFERÊNCIA BCO AG CONTA",
                "DATA DE PAGAMENTO SALÁRIO",
                "EMPRESA FICTICIA LTDA 00.000.000/0001-00",
                "01 00XX00 Cargo Ficticio 0 0",
                "Pessoa Ficticia 00000"));
        if (referencia != null) {
            linhas.add(referencia);
        }
        if (pagamento != null) {
            linhas.add(pagamento);
        }
        linhas.add("CONTA QTDE VENCIMENTOS DESCONTOS");
        linhas.addAll(itens);
        if (comBase) {
            linhas.addAll(List.of(
                    "----- BASE / OUTROS ----- ----- -------- --------",
                    "5501 Base IR 4.550,00",
                    "1330 FGTS RecMes - Remun 400,00",
                    "3621 Capital Seguro de Vida 100.000,00"));
        }
        linhas.add("VENCIMENTOS DESCONTOS LÍQUIDO");
        linhas.add(totais);
        return linhas;
    }
}
