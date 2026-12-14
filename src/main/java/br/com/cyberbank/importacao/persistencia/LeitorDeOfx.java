package br.com.cyberbank.importacao.persistencia;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.ExtratoOfx;
import br.com.cyberbank.importacao.dominio.OfxGateway;
import br.com.cyberbank.importacao.dominio.TextoNormalizado;
import br.com.cyberbank.importacao.dominio.TransacaoOfx;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LeitorDeOfx implements OfxGateway {

    public static final int TAMANHO_MAXIMO = 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(LeitorDeOfx.class);
    private static final Pattern TAG = Pattern.compile("<(/?)([A-Za-z0-9.]+)>([^<]*)");
    private static final Pattern CHARSET = Pattern.compile("CHARSET:\\s*([A-Za-z0-9-]+)");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("uuuuMMdd");
    private static final Set<String> BLOCOS = Set.of("BANKTRANLIST", "LEDGERBAL", "AVAILBAL", "BALLIST");
    private static final Set<String> TIPOS_DE_DEBITO =
            Set.of("DEBIT", "POS", "FEE", "SRVCHG", "ATM", "CHECK");

    @Override
    public ExtratoOfx ler(byte[] arquivo) {
        try {
            ExtratoOfx extrato = interpretar(texto(arquivo));
            log.info("ofx lido: {} a {}, {} transacoes", extrato.de(), extrato.ate(),
                    extrato.transacoes().size());
            return extrato;
        } catch (RegraDeDominioException recusa) {
            log.info("ofx recusado: {}", recusa.codigo());
            throw recusa;
        }
    }

    static String texto(byte[] arquivo) {
        if (arquivo == null || arquivo.length == 0 || arquivo.length > TAMANHO_MAXIMO) {
            throw recusa();
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(arquivo)).toString();
        } catch (CharacterCodingException naoEUtf8) {
            String comoLatin = new String(arquivo, StandardCharsets.ISO_8859_1);
            return new String(arquivo, charsetDoCabecalho(comoLatin));
        }
    }

    private static Charset charsetDoCabecalho(String cabecalho) {
        Matcher achado = CHARSET.matcher(cabecalho);
        if (achado.find() && achado.group(1).toUpperCase(Locale.ROOT).contains("8859")) {
            return StandardCharsets.ISO_8859_1;
        }
        return Charset.forName("windows-1252");
    }

    static ExtratoOfx interpretar(String texto) {
        String inicio = texto.stripLeading().replace("﻿", "");
        if (!(inicio.startsWith("OFXHEADER") || inicio.startsWith("<?xml")
                || inicio.startsWith("<OFX"))) {
            throw recusa();
        }
        int corpo = texto.indexOf("<OFX>");
        if (corpo < 0) {
            throw recusa();
        }

        List<TransacaoOfx> transacoes = new ArrayList<>();
        Map<String, String> transacao = null;
        Map<String, String> fora = new HashMap<>();
        String bloco = "";
        boolean noRendimento = false;
        Long rendimento = null;
        boolean deCartao = false;

        Matcher tag = TAG.matcher(texto.substring(corpo));
        while (tag.find()) {
            boolean fecha = !tag.group(1).isEmpty();
            String nome = tag.group(2).toUpperCase(Locale.ROOT);
            String valor = entidades(tag.group(3).trim());

            if (nome.equals("STMTTRN")) {
                if (transacao != null) {
                    transacoes.add(transacao(transacao));
                }
                transacao = fecha ? null : new HashMap<>();
                continue;
            }
            if (fecha) {
                if (nome.equals("BANKTRANLIST") && transacao != null) {
                    transacoes.add(transacao(transacao));
                    transacao = null;
                }
                continue;
            }
            if (BLOCOS.contains(nome)) {
                bloco = nome;
            }
            if (nome.equals("CREDITCARDMSGSRSV1")) {
                deCartao = true;
            }
            if (valor.isEmpty()) {
                continue;
            }
            if (bloco.equals("BALLIST") && transacao == null) {
                if (nome.equals("NAME")) {
                    noRendimento = TextoNormalizado.de(valor).startsWith("rendimento");
                } else if (nome.equals("VALUE") && noRendimento && rendimento == null) {
                    rendimento = centavos(valor);
                }
                continue;
            }
            if (transacao != null) {
                transacao.putIfAbsent(nome, valor);
            } else {
                fora.putIfAbsent(bloco + "." + nome, valor);
            }
        }
        if (transacao != null) {
            transacoes.add(transacao(transacao));
        }
        if (transacoes.isEmpty()) {
            throw recusa();
        }

        String saldo = fora.get("LEDGERBAL.BALAMT");
        return new ExtratoOfx(
                diaOuNulo(fora.get("BANKTRANLIST.DTSTART")),
                diaOuNulo(fora.get("BANKTRANLIST.DTEND")),
                saldo == null ? null : centavos(saldo),
                diaOuNulo(fora.get("LEDGERBAL.DTASOF")),
                rendimento, deCartao, transacoes);
    }

    private static TransacaoOfx transacao(Map<String, String> campos) {
        String data = campos.get("DTPOSTED");
        String valor = campos.get("TRNAMT");
        if (data == null || valor == null) {
            throw recusa();
        }
        String descricao = campos.getOrDefault("MEMO", campos.getOrDefault("NAME", "Sem descrição"));
        String tipo = campos.getOrDefault("TRNTYPE", "").toUpperCase(Locale.ROOT);
        return new TransacaoOfx(dia(data), centavos(valor), descricao,
                TIPOS_DE_DEBITO.contains(tipo));
    }

    private static LocalDate diaOuNulo(String valor) {
        return valor == null ? null : dia(valor);
    }

    private static LocalDate dia(String valor) {
        if (valor.length() < 8) {
            throw recusa();
        }
        try {
            return LocalDate.parse(valor.substring(0, 8), DIA);
        } catch (DateTimeParseException ilegivel) {
            throw recusa();
        }
    }

    static long centavos(String valor) {
        String numero = valor.trim();
        if (numero.contains(",") && numero.contains(".")) {
            numero = numero.replace(".", "").replace(',', '.');
        } else {
            numero = numero.replace(',', '.');
        }
        try {
            return new BigDecimal(numero).movePointRight(2).longValueExact();
        } catch (NumberFormatException | ArithmeticException ilegivel) {
            throw recusa();
        }
    }

    private static String entidades(String valor) {
        return valor.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&nbsp;", " ").replace("&amp;", "&");
    }

    private static RegraDeDominioException recusa() {
        return new RegraDeDominioException(CodigoDeErro.OFX_INVALIDO);
    }
}
