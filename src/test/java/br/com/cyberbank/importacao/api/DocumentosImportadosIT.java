package br.com.cyberbank.importacao.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.persistencia.BancoDeTeste;
import br.com.cyberbank.fatura.dominio.CicloDaFatura;
import br.com.cyberbank.importacao.persistencia.BoletoFicticio;
import br.com.cyberbank.importacao.persistencia.HoleriteFicticio;
import br.com.cyberbank.importacao.persistencia.OfxFicticio;
import br.com.cyberbank.importacao.persistencia.PdfSintetico;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@SuppressWarnings("unchecked")
class DocumentosImportadosIT {

    private static final DateTimeFormatter OFX = DateTimeFormatter.ofPattern("uuuuMMdd");
    private static final CicloDaFatura CICLO = new CicloDaFatura(18, 7);
    private static final String BOLETOS = "/importacoes/leituras";
    private static final String HOLERITES = "/importacoes/holerites/leituras";
    private static final String FATURAS = "/importacoes/faturas-ofx/leituras";
    private static final String EXTRATOS = "/importacoes/extratos-ofx/leituras";

    @Container
    static final PostgreSQLContainer POSTGRES = BancoDeTeste.novoContainer();

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", () -> BancoDeTeste.APLICACAO);
        registro.add("spring.datasource.password", () -> BancoDeTeste.SENHA_DA_APLICACAO);
        registro.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registro.add("spring.flyway.user", () -> BancoDeTeste.DONO);
        registro.add("spring.flyway.password", () -> BancoDeTeste.SENHA_DO_DONO);
        registro.add("cyberbank.argon2.memoria", () -> 1024);
        registro.add("cyberbank.argon2.iteracoes", () -> 1);
        registro.add("cyberbank.argon2.paralelismo", () -> 1);
    }

    @LocalServerPort
    private int porta;

    private static byte[] boleto() {
        return PdfSintetico.comTexto(BoletoFicticio.padrao().linhas());
    }

    private static LocalDate hoje() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }

    @Test
    void o_boleto_reabre_igual_conta_o_que_foi_resolvido_e_excluir_devolve_a_pendencia() {
        var sessao = novaSessao("boleto");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer casa = criarCategoria(sessao, "Casa", "SAIDA");

        var leitura = enviar(sessao, BOLETOS, conta, boleto()).getBody();

        assertThat(leitura).containsEntry("contaId", conta).containsEntry("resolvidas", List.of())
                .doesNotContainKey("nossoNumero");
        assertThat(reabrir(sessao, BOLETOS, leitura.get("documentoId")).getBody())
                .isEqualTo(leitura);
        assertThat(documentos(sessao)).singleElement().satisfies(documento -> assertThat(documento)
                .containsEntry("tipo", "BOLETO_CONDOMINIO_NEON").containsEntry("contaId", conta)
                .containsEntry("referencia", "12/2025").containsEntry("data", "2025-12-19")
                .containsEntry("valor", 58000).containsEntry("linhas", 5)
                .containsEntry("resolvidas", 0).containsEntry("pendentes", 5));

        var lancados = lancarDoBoleto(sessao, conta, casa, leitura, 1, 2, 3, 4);
        assertThat(ignorar(sessao, leitura, List.of(5), true).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(contagem(sessao)).containsExactly(tuple(5, 5, 0));
        var resolvido = reabrir(sessao, BOLETOS, leitura.get("documentoId")).getBody();
        assertThat(itens(resolvido)).isEmpty();
        assertThat(resolvido).containsEntry("valorJaLancado", 50800);
        assertThat(resolvidas(resolvido)).extracting(r -> r.get("linha"), r -> r.get("destino"))
                .containsExactly(tuple(1, "LANCADA"), tuple(2, "LANCADA"), tuple(3, "LANCADA"),
                        tuple(4, "LANCADA"), tuple(5, "IGNORADA"));
        assertThat((List<Map<String, Object>>) resolvidas(resolvido).getFirst().get("lancamentos"))
                .singleElement().satisfies(feito -> assertThat(feito)
                        .containsEntry("id", lancados.getFirst()).containsEntry("categoria", "Casa")
                        .containsEntry("sentido", "SAIDA").containsEntry("valor", 8000));

        assertThat(ignorar(sessao, leitura, List.of(1), true).getBody())
                .containsEntry("codigo", "LINHA_JA_LANCADA");
        assertThat(ignorar(sessao, leitura, List.of(9), true).getBody())
                .containsEntry("codigo", "VALIDACAO");
        assertThat(ignorar(sessao, leitura, List.of(), null).getBody())
                .containsEntry("codigo", "VALIDACAO");

        var reenviado = enviar(sessao, BOLETOS, conta, boleto()).getBody();
        assertThat(reenviado).as("reenviar atualiza o mesmo quadrado e mantém o ignorado")
                .isEqualTo(resolvido);
        assertThat(contagem(sessao)).containsExactly(tuple(5, 5, 0));

        ignorar(sessao, leitura, List.of(5), false);
        troca(http().delete().uri(caminho(sessao, "/lancamentos/" + lancados.getFirst())), sessao);
        assertThat(contagem(sessao)).containsExactly(tuple(5, 3, 2));
        assertThat(itens(reabrir(sessao, BOLETOS, leitura.get("documentoId")).getBody()))
                .extracting(item -> item.get("linha")).containsExactly(1, 5);
    }

    @Test
    void o_holerite_reabre_igual_e_a_fonte_errada_nao_acha() {
        var sessao = novaSessao("holerite");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);

        var leitura = enviar(sessao, HOLERITES, conta,
                PdfSintetico.comTexto(HoleriteFicticio.padrao().linhas())).getBody();

        assertThat(reabrir(sessao, HOLERITES, leitura.get("documentoId")).getBody())
                .isEqualTo(leitura);
        assertThat(documentos(sessao)).singleElement().satisfies(documento -> assertThat(documento)
                .containsEntry("tipo", "HOLERITE").containsEntry("referencia", "03/2027")
                .containsEntry("data", "2027-03-31").containsEntry("valor", 225000)
                .containsEntry("linhas", 4).containsEntry("pendentes", 4));
        assertThat(reabrir(sessao, BOLETOS, leitura.get("documentoId")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ignorar(sessao, leitura, List.of(2, 3, 4), true).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(contagem(sessao)).containsExactly(tuple(4, 3, 1));
    }

    @Test
    void a_fatura_em_andamento_atualiza_o_mesmo_quadrado_e_a_contagem_bate_com_a_pagina() {
        var sessao = novaSessao("fatura");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer cartao = criarCartao(sessao, conta);
        Integer meio = meioDe(sessao, cartao, "CREDITO");
        Integer casa = criarCategoria(sessao, "Casa", "SAIDA");
        YearMonth aberta = CICLO.competenciaCorrenteEm(hoje());
        lancarAMao(sessao, meio, casa, 5000, hoje());

        assertThat(enviar(sessao, FATURAS, cartao, fatura(aberta, "-999.00", false)).getBody())
                .containsEntry("documentoId", null);
        assertThat(documentos(sessao)).as("fatura que não confere não vira quadrado").isEmpty();

        var leitura = enviar(sessao, FATURAS, cartao, fatura(aberta, "-251.75", false)).getBody();
        assertThat(reabrir(sessao, FATURAS, leitura.get("documentoId")).getBody())
                .isEqualTo(leitura);
        assertThat(contagem(sessao)).as("o pagamento da fatura anterior não conta")
                .containsExactly(tuple(3, 0, 3));

        var comNova = enviar(sessao, FATURAS, cartao, fatura(aberta, "-281.75", true)).getBody();
        assertThat(comNova).containsEntry("documentoId", leitura.get("documentoId"));
        assertThat(contagem(sessao)).containsExactly(tuple(4, 0, 4));
        assertThat(documentos(sessao).getFirst()).containsEntry("valor", 28175)
                .containsEntry("de", CICLO.fechamentoDe(aberta.minusMonths(1)).toString());

        var porNome = new HashMap<Object, Map<String, Object>>();
        itens(comNova).forEach(item -> porNome.put(item.get("descricao"), item));
        assertThat(porNome.get("Padaria Central")).containsEntry("estado", "LANCADO_A_MAO");
        var casada = daFatura(porNome.get("Padaria Central"));
        casada.put("casarCom", porNome.get("Padaria Central").get("lancamentoId"));
        var parcela = daFatura(porNome.get("Loja Y - Parcela 2/5"));
        parcela.put("categoriaId", casa);
        Map<String, Object> corpo = new HashMap<>(Map.of("contaId", cartao, "meioId", meio,
                "competencia", aberta.toString(), "itens", List.of(casada, parcela),
                "ignorados", List.of(porNome.get("Farmacia").get("chave"))));
        assertThat(troca(http().post().uri(caminho(sessao, "/importacoes/faturas-ofx/lancamentos"))
                .body(corpo), sessao).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(contagem(sessao)).containsExactly(tuple(4, 3, 1));
        var depois = reabrir(sessao, FATURAS, leitura.get("documentoId")).getBody();
        assertThat(resolvidas(depois)).extracting(r -> r.get("descricao"), r -> r.get("destino"))
                .containsExactlyInAnyOrder(tuple("Padaria Central", "JA_ESTAVA_NO_SISTEMA"),
                        tuple("Loja Y - Parcela 2/5", "LANCADA"), tuple("Farmacia", "IGNORADA"));
        assertThat(ignorar(sessao, leitura, List.of(1), true).getBody())
                .containsEntry("codigo", "DOCUMENTO_DE_OUTRO_TIPO");
    }

    @Test
    void o_pagamento_de_fatura_adiado_casa_ao_reabrir_o_extrato() {
        var sessao = novaSessao("extrato");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer laranja = criarCorrente(sessao, "Laranja", 0L);
        Integer cartao = criarCartao(sessao, conta);
        YearMonth anterior = CICLO.competenciaCorrenteEm(hoje()).minusMonths(1);
        LocalDate vencimento = CICLO.vencimentoDe(anterior);
        var arquivo = OfxFicticio.vazio()
                .periodo(vencimento.minusDays(6).format(OFX), vencimento.format(OFX))
                .com("DEBIT", vencimento.minusDays(5).format(OFX), "-120.00", "p", "Pagamento de fatura")
                .com("DEBIT", vencimento.minusDays(4).format(OFX), "-10.00", "a", "Transferência enviada pelo Pix - PADARIA")
                .com("DEBIT", vencimento.minusDays(3).format(OFX), "-20.00", "b", "Transferência enviada pelo Pix - EU MESMO")
                .com("DEBIT", vencimento.minusDays(2).format(OFX), "-30.00", "c", "Transferência enviada pelo Pix - CAFE")
                .saldo("0.00").daConta();

        var leitura = enviar(sessao, EXTRATOS, conta, arquivo).getBody();
        assertThat(reabrir(sessao, EXTRATOS, leitura.get("documentoId")).getBody())
                .isEqualTo(leitura);
        assertThat(enviar(sessao, EXTRATOS, conta, arquivo).getBody()).isEqualTo(leitura);
        assertThat(contagem(sessao)).containsExactly(tuple(4, 0, 4));

        var lidos = itens(leitura);
        assertThat(lidos.getFirst()).containsEntry("casamento", null);
        var transferida = doExtrato(lidos.get(2), "TRANSFERIR");
        transferida.put("outraContaId", laranja);
        assertThat(efetivarExtrato(sessao, conta, leitura,
                List.of(doExtrato(lidos.get(1), "LANCAR"), transferida),
                List.of(lidos.get(3).get("chave"))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(contagem(sessao)).containsExactly(tuple(4, 3, 1));

        LocalDate inicio = CICLO.fechamentoDe(anterior.minusMonths(1));
        var fatura = itens(enviar(sessao, FATURAS, cartao, OfxFicticio.vazio()
                .periodo(inicio.format(OFX), CICLO.fechamentoDe(anterior).format(OFX))
                .com("DEBIT", inicio.plusDays(2).format(OFX), "-100.00", "d", "Mercado")
                .saldo("-100.00").bytes(StandardCharsets.UTF_8)).getBody());
        assertThat(troca(http().post().uri(caminho(sessao, "/importacoes/faturas-ofx/lancamentos"))
                .body(Map.of("contaId", cartao, "meioId", meioDe(sessao, cartao, "CREDITO"),
                        "competencia", anterior.toString(),
                        "pagamento", Map.of("contaId", conta, "data", vencimento.toString()),
                        "itens", List.of(daFatura(fatura.getFirst())))), sessao)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var reaberta = reabrir(sessao, EXTRATOS, leitura.get("documentoId")).getBody();
        var pagamento = itens(reaberta).getFirst();
        assertThat((Map<String, Object>) pagamento.get("casamento"))
                .containsEntry("tipo", "PAGAMENTO_DE_FATURA");
        var casada = doExtrato(pagamento, "CASAR");
        casada.put("lancamentoIds",
                ((Map<String, Object>) pagamento.get("casamento")).get("lancamentoIds"));
        assertThat(efetivarExtrato(sessao, conta, reaberta, List.of(casada), List.of())
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(resolvidas(reabrir(sessao, EXTRATOS, leitura.get("documentoId")).getBody()))
                .extracting(r -> r.get("destino")).containsExactly("JA_ESTAVA_NO_SISTEMA",
                        "LANCADA", "TRANSFERENCIA", "IGNORADA");
        assertThat(contagem(sessao)).containsExactlyInAnyOrder(tuple(4, 4, 0), tuple(1, 1, 0));
    }

    @Test
    void remover_da_lista_mantem_os_lancamentos_e_reenviar_volta_com_o_que_ja_foi_resolvido() {
        var sessao = novaSessao("remover");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer casa = criarCategoria(sessao, "Casa", "SAIDA");
        var leitura = enviar(sessao, BOLETOS, conta, boleto()).getBody();
        var lancados = lancarDoBoleto(sessao, conta, casa, leitura, 1, 2);

        assertThat(remover(sessao, leitura).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(documentos(sessao)).isEmpty();
        assertThat(reabrir(sessao, BOLETOS, leitura.get("documentoId")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(remover(sessao, leitura).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(lancados).allSatisfy(id -> assertThat(troca(http().get()
                .uri(caminho(sessao, "/lancamentos/" + id)), sessao).getStatusCode())
                .isEqualTo(HttpStatus.OK));
        enviar(sessao, BOLETOS, conta, boleto());
        assertThat(contagem(sessao)).containsExactly(tuple(5, 2, 3));
    }

    @Test
    void outro_ambiente_nao_acha_leitor_nao_altera_e_o_recusado_nao_e_guardado() {
        var sessao = novaSessao("dona");
        var vizinha = novaSessao("vizinha");
        var leitora = novaSessao("leitora");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        var leitura = enviar(sessao, BOLETOS, conta, boleto()).getBody();

        assertThat(documentos(vizinha)).isEmpty();
        assertThat(reabrir(vizinha, BOLETOS, leitura.get("documentoId")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ignorar(vizinha, leitura, List.of(1), true).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(remover(vizinha, leitura).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(enviar(vizinha, BOLETOS, conta, boleto()).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        troca(http().post().uri(caminho(sessao, "/convites"))
                .body(Map.of("email", "leitora@exemplo.com", "papel", "LEITOR")), sessao);
        var convite = itens(troca(http().get().uri("/api/v1/convites"), leitora).getBody())
                .getFirst().get("id");
        troca(http().post().uri("/api/v1/convites/" + convite + "/aceite"), leitora);
        var comoLeitora = new Sessao(sessao.ambienteId(), leitora.cookie());
        assertThat(documentos(comoLeitora)).hasSize(1);
        assertThat(enviar(comoLeitora, BOLETOS, conta, boleto()).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ignorar(comoLeitora, leitura, List.of(1), true).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(remover(comoLeitora, leitura).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        var limpa = novaSessao("limpa");
        Integer daLimpa = criarCorrente(limpa, "Roxa", 0L);
        assertThat(enviar(limpa, BOLETOS, daLimpa, PdfSintetico.comTexto(BoletoFicticio.padrao()
                .comValorDoDocumento("579,00").linhas())).getBody())
                .containsEntry("codigo", "COMPOSICAO_NAO_CONFERE");
        assertThat(documentos(limpa)).isEmpty();
    }

    private static byte[] fatura(YearMonth aberta, String saldo, boolean comFarmacia) {
        String dia = hoje().format(OFX);
        OfxFicticio arquivo = OfxFicticio.vazio().periodo(
                CICLO.fechamentoDe(aberta.minusMonths(1)).format(OFX),
                CICLO.fechamentoDe(aberta).format(OFX));
        if (comFarmacia) {
            arquivo.com("DEBIT", dia, "-30.00", "z9", "Farmacia");
        }
        return arquivo.com("DEBIT", dia, "-50.00", "a1", "Padaria Central")
                .com("DEBIT", dia, "-1.75", "a1", "IOF de Loja X")
                .com("CREDIT", dia, "300.00", "b2", "Pagamento recebido")
                .com("DEBIT", dia, "-200.00", "c3", "Loja Y - Parcela 2/5")
                .saldo(saldo).bytes(StandardCharsets.UTF_8);
    }

    private static Map<String, Object> daFatura(Map<String, Object> lido) {
        Map<String, Object> item = new HashMap<>();
        for (String campo : List.of("chave", "data", "descricao", "valor")) {
            item.put(campo, lido.get(campo));
        }
        var parcela = (Map<String, Object>) lido.get("parcela");
        if (parcela != null) {
            item.put("parcela", Map.of("numero", parcela.get("numero"), "de", parcela.get("de"),
                    "compra", parcela.get("compra")));
        }
        return item;
    }

    private static Map<String, Object> doExtrato(Map<String, Object> lido, String decisao) {
        Map<String, Object> item = new HashMap<>();
        for (String campo : List.of("chave", "data", "descricao", "valor", "tipo", "meioId")) {
            item.put(campo, lido.get(campo));
        }
        item.put("decisao", decisao);
        return item;
    }

    private ResponseEntity<Map<String, Object>> efetivarExtrato(Sessao sessao, Integer conta,
            Map<String, Object> leitura, List<Map<String, Object>> itens, List<Object> ignoradas) {
        var periodo = (Map<String, Object>) leitura.get("periodo");
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("contaId", conta);
        corpo.put("de", periodo.get("de"));
        corpo.put("ate", periodo.get("ate"));
        corpo.put("saldoInicial",
                ((Map<String, Object>) leitura.get("saldos")).get("inicialDoBanco"));
        corpo.put("redefinirAbertura", false);
        corpo.put("itens", new ArrayList<>(itens));
        corpo.put("ignoradas", ignoradas);
        return troca(http().post().uri(caminho(sessao, "/importacoes/extratos-ofx/lancamentos"))
                .body(corpo), sessao);
    }

    private List<Integer> lancarDoBoleto(Sessao sessao, Integer conta, Integer categoria,
            Map<String, Object> leitura, Integer... linhas) {
        var escolhidas = List.of(linhas);
        var resposta = troca(http().post().uri(caminho(sessao, "/importacoes/lancamentos"))
                .body(Map.of("tipo", "BOLETO_CONDOMINIO_NEON",
                        "meioId", meioDe(sessao, conta, "BOLETO"),
                        "itens", itens(leitura).stream()
                                .filter(item -> escolhidas.contains(item.get("linha")))
                                .map(item -> Map.of("documento", leitura.get("documento"),
                                        "linha", item.get("linha"),
                                        "descricao", item.get("descricao"),
                                        "valor", item.get("valor"), "categoriaId", categoria))
                                .toList())), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return itens(resposta.getBody()).stream()
                .map(item -> (Integer) item.get("lancamentoId")).toList();
    }

    private void lancarAMao(Sessao sessao, Integer meio, Integer categoria, int valor,
            LocalDate dia) {
        assertThat(troca(http().post().uri(caminho(sessao, "/lancamentos")).body(Map.of(
                "meioId", meio, "categoriaId", categoria, "sentido", "SAIDA", "valor", valor,
                "dataEvento", dia.toString(), "descricao", "Padaria")), sessao).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }

    private static List<Map<String, Object>> itens(Map<String, Object> corpo) {
        return (List<Map<String, Object>>) corpo.get("itens");
    }

    private static List<Map<String, Object>> resolvidas(Map<String, Object> leitura) {
        return (List<Map<String, Object>>) leitura.get("resolvidas");
    }

    private List<Map<String, Object>> documentos(Sessao sessao) {
        return itens(troca(http().get().uri(caminho(sessao, "/importacoes/documentos")), sessao)
                .getBody());
    }

    private List<Tuple> contagem(Sessao sessao) {
        return documentos(sessao).stream().map(documento -> tuple(documento.get("linhas"),
                documento.get("resolvidas"), documento.get("pendentes"))).toList();
    }

    private ResponseEntity<Map<String, Object>> reabrir(Sessao sessao, String rota, Object id) {
        return troca(http().get().uri(caminho(sessao, rota + "/" + id)), sessao);
    }

    private ResponseEntity<Map<String, Object>> ignorar(Sessao sessao,
            Map<String, Object> leitura, List<Integer> linhas, Boolean ignorada) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("linhas", linhas);
        corpo.put("ignorada", ignorada);
        return troca(http().put().uri(caminho(sessao, "/importacoes/documentos/"
                + leitura.get("documentoId") + "/ignoradas")).body(corpo), sessao);
    }

    private ResponseEntity<Map<String, Object>> remover(Sessao sessao,
            Map<String, Object> leitura) {
        return troca(http().delete().uri(caminho(sessao, "/importacoes/documentos/"
                + leitura.get("documentoId"))), sessao);
    }

    private ResponseEntity<Map<String, Object>> enviar(Sessao sessao, String rota, Integer conta,
            byte[] bytes) {
        LinkedMultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        partes.add("contaId", conta.toString());
        partes.add("perfil", "NUBANK");
        partes.add("tipo", "BOLETO_CONDOMINIO_NEON");
        HttpHeaders doArquivo = new HttpHeaders();
        doArquivo.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        partes.add("arquivo", new HttpEntity<>(new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "arquivo";
            }
        }, doArquivo));
        return troca(http().post().uri(caminho(sessao, rota))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(partes), sessao);
    }

    private Integer criarCorrente(Sessao sessao, String nome, Long saldo) {
        var resposta = troca(http().post().uri(caminho(sessao, "/contas")).body(Map.of(
                "nome", nome, "tipo", "CORRENTE", "saldoInicial", saldo,
                "meios", List.of("PIX", "BOLETO", "TED", "DEBITO"))), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private Integer criarCartao(Sessao sessao, Integer pagadora) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", "Roxo", "tipo", "CARTAO",
                "meios", List.of(), "cartoes", List.of("Físico"), "diaVencimento", 18,
                "diasAntesFechamento", 7, "limite", 1000000));
        corpo.put("contaPagadoraPadraoId", pagadora);
        var resposta = troca(http().post().uri(caminho(sessao, "/contas")).body(corpo), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    @SuppressWarnings("unchecked")
    private Integer meioDe(Sessao sessao, Integer contaId, String tipo) {
        var meios = (List<Map<String, Object>>) troca(
                http().get().uri(caminho(sessao, "/meios-de-pagamento")), sessao)
                .getBody().get("itens");
        return (Integer) meios.stream().filter(m -> contaId.equals(m.get("contaId")) && tipo.equals(m.get("tipo")))
                .findFirst().orElseThrow().get("id");
    }

    private Integer criarCategoria(Sessao sessao, String nome, String sentido) {
        var resposta = troca(http().post().uri(caminho(sessao, "/categorias"))
                .body(Map.of("nome", nome, "sentido", sentido, "cor", "OCRE")), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private record Sessao(Integer ambienteId, String cookie) {
    }

    private String caminho(Sessao sessao, String sufixo) {
        return "/api/v1/ambientes/" + sessao.ambienteId() + sufixo;
    }

    private RestClient http() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + porta)
                .defaultStatusHandler(status -> true, (requisicao, resposta) -> { })
                .build();
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> troca(RestClient.RequestHeadersSpec<?> spec,
            Sessao sessao) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) spec
                .header(HttpHeaders.COOKIE, sessao.cookie())
                .retrieve()
                .toEntity(Map.class);
    }

    @SuppressWarnings("unchecked")
    private Sessao novaSessao(String apelido) {
        String email = apelido + "@exemplo.com";
        http().post().uri("/api/v1/usuarios")
                .body(Map.of("nome", apelido, "email", email, "senha", "uma senha longa"))
                .retrieve().toBodilessEntity();
        String cookie = http().post().uri("/api/v1/sessoes")
                .body(Map.of("email", email, "senha", "uma senha longa"))
                .retrieve().toBodilessEntity()
                .getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";")[0];
        var ambientes = (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) http().get()
                .uri("/api/v1/ambientes").header(HttpHeaders.COOKIE, cookie)
                .retrieve().toEntity(Map.class);
        List<Map<String, Object>> itens =
                (List<Map<String, Object>>) ambientes.getBody().get("itens");
        return new Sessao((Integer) itens.get(0).get("id"), cookie);
    }
}
