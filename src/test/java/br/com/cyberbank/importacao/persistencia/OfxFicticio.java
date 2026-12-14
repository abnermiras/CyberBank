package br.com.cyberbank.importacao.persistencia;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class OfxFicticio {

    private final List<String> transacoes = new ArrayList<>();
    private String saldo = "-251.75";
    private String de = "20270211";
    private String ate = "20270311";
    private String rendimento;

    public static OfxFicticio vazio() {
        return new OfxFicticio();
    }

    public static OfxFicticio padrao() {
        return new OfxFicticio()
                .com("DEBIT", "20270305", "-50.00", "a1", "Padaria Central")
                .com("DEBIT", "20270305", "-1.75", "a1", "IOF de \"Loja X\"")
                .com("CREDIT", "20270220", "300.00", "b2", "Pagamento recebido")
                .com("DEBIT", "20270211", "-200.00", "c3", "Loja Y - Parcela 2/5");
    }

    public OfxFicticio com(String tipo, String dia, String valor, String fitid, String memo) {
        transacoes.add("<STMTTRN>\n<TRNTYPE>" + tipo + "\n<DTPOSTED>" + dia
                + "000000[-3:BRT]\n<TRNAMT>" + valor + "\n<FITID>" + fitid + "\n<MEMO>" + memo
                + "\n</STMTTRN>");
        return this;
    }

    public OfxFicticio saldo(String valor) {
        this.saldo = valor;
        return this;
    }

    public OfxFicticio periodo(String de, String ate) {
        this.de = de;
        this.ate = ate;
        return this;
    }

    public OfxFicticio rendimento(String valor) {
        this.rendimento = valor;
        return this;
    }

    public byte[] daConta() {
        StringBuilder corpo = new StringBuilder();
        for (String transacao : transacoes) {
            corpo.append(transacao.replaceAll("<(TRNTYPE|DTPOSTED|TRNAMT|FITID|MEMO)>([^\\n]*)",
                    "<$1>$2</$1>")).append('\n');
        }
        return ("OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\nENCODING:UTF-8\nCHARSET:NONE\n"
                + "<OFX>\n<BANKMSGSRSV1>\n<STMTTRNRS>\n<STMTRS>\n<CURDEF>BRL</CURDEF>\n"
                + "<BANKACCTFROM>\n<ACCTID>conta-ficticia</ACCTID>\n</BANKACCTFROM>\n"
                + "<BANKTRANLIST>\n<DTSTART>" + de + "000000[-3:BRT]</DTSTART>\n<DTEND>" + ate
                + "000000[-3:BRT]</DTEND>\n" + corpo + "</BANKTRANLIST>\n<LEDGERBAL>\n<BALAMT>"
                + saldo + "</BALAMT>\n<DTASOF>" + ate + "000000[-3:BRT]</DTASOF>\n</LEDGERBAL>\n"
                + (rendimento == null ? "" : "<BALLIST>\n<BAL>\n<NAME>RENDIMENTO LIQUIDO</NAME>\n"
                        + "<DESC>RENDIMENTO LIQUIDO NO PERIODO</DESC>\n<BALTYPE>NUMBER</BALTYPE>\n"
                        + "<VALUE>" + rendimento + "</VALUE>\n</BAL>\n</BALLIST>\n")
                + "</STMTRS>\n</STMTTRNRS>\n</BANKMSGSRSV1>\n</OFX>")
                .getBytes(StandardCharsets.UTF_8);
    }

    public String sgml() {
        return "OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\nSECURITY:NONE\nENCODING:USASCII\n"
                + "CHARSET:1252\nCOMPRESSION:NONE\nOLDFILEUID:NONE\nNEWFILEUID:NONE\n"
                + "<OFX>\n<SIGNONMSGSRSV1>\n<SONRS>\n<STATUS>\n<CODE>0\n</STATUS>\n"
                + "<DTSERVER>20270312120000[0:GMT]\n</SONRS>\n</SIGNONMSGSRSV1>\n"
                + "<CREDITCARDMSGSRSV1>\n<CCSTMTTRNRS>\n<CCSTMTRS>\n<CURDEF>BRL\n"
                + "<CCACCTFROM>\n<ACCTID>conta-ficticia\n</CCACCTFROM>\n<BANKTRANLIST>\n"
                + "<DTSTART>" + de + "000000[-3:BRT]\n<DTEND>" + ate + "000000[-3:BRT]\n"
                + String.join("\n", transacoes) + "\n</BANKTRANLIST>\n"
                + (saldo == null ? "" : "<LEDGERBAL>\n<BALAMT>" + saldo + "\n<DTASOF>" + ate
                        + "\n</LEDGERBAL>\n")
                + "</CCSTMTRS>\n</CCSTMTTRNRS>\n</CREDITCARDMSGSRSV1>\n</OFX>\n";
    }

    public String xml() {
        StringBuilder corpo = new StringBuilder();
        for (String transacao : transacoes) {
            corpo.append(transacao.replaceAll("<(TRNTYPE|DTPOSTED|TRNAMT|FITID|MEMO)>([^\\n]*)",
                    "<$1>$2</$1>"));
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<?OFX OFXHEADER=\"200\" VERSION=\"220\" SECURITY=\"NONE\"?>\n"
                + "<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>BRL</CURDEF>"
                + "<BANKTRANLIST><DTSTART>" + de + "</DTSTART><DTEND>" + ate + "</DTEND>"
                + corpo.toString().replace("&", "&amp;").replace("\"", "&quot;")
                + "</BANKTRANLIST>"
                + (saldo == null ? "" : "<LEDGERBAL><BALAMT>" + saldo + "</BALAMT></LEDGERBAL>")
                + "</STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>";
    }

    public byte[] bytes(Charset charset) {
        return sgml().getBytes(charset);
    }
}
