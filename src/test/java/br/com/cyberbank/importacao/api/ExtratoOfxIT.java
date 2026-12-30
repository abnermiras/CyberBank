package br.com.cyberbank.importacao.api;

import static org.assertj.core.api.Assertions.assertThat;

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
import br.com.cyberbank.importacao.dominio.IdentidadeDeHolerite;
import br.com.cyberbank.importacao.persistencia.BoletoFicticio;
import br.com.cyberbank.importacao.persistencia.OfxFicticio;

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
class ExtratoOfxIT {

    private static final DateTimeFormatter OFX = DateTimeFormatter.ofPattern("uuuuMMdd");
    private static final String BOLETO =
            BoletoFicticio.LINHA_DIGITAVEL.replaceAll("\\D", "");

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

    private static OfxFicticio dezembro() {
        return OfxFicticio.vazio().periodo("20251201", "20251231");
    }

    @Test
    void o_primeiro_extrato_redefine_a_abertura_e_o_saldo_fecha_com_o_do_banco() {
        var sessao = novaSessao("abertura");
        Integer conta = criarCorrente(sessao, "Roxa", 777700L);
        Integer gasto = criarCategoria(sessao, "Casa", "SAIDA");
        byte[] arquivo = dezembro()
                .com("DEBIT", "20251205", "-100.00", "a", "Transferência enviada pelo Pix - PADARIA - 11.222.333/0001-44 - BCO X")
                .com("CREDIT", "20251210", "50.00", "b", "Transferência recebida pelo Pix - FULANO")
                .saldo("1151.00").rendimento("1.00").daConta();

        var leitura = ler(sessao, conta, arquivo).getBody();

        assertThat((Map<String, Object>) leitura.get("abertura"))
                .containsEntry("saldoAtual", 777700).containsEntry("dia", "2025-11-30")
                .containsEntry("saldo", 120000);
        assertThat((Map<String, Object>) leitura.get("saldos"))
                .containsEntry("inicialDoBanco", 120000).containsEntry("finalDoBanco", 115100)
                .containsEntry("inicialDoSistema", 120000).containsEntry("finalDoSistema", 120000);
        var itens = itens(leitura);
        assertThat(itens).extracting(i -> i.get("descricao"))
                .containsExactly("PADARIA", "FULANO", "Rendimento");
        assertThat(itens.get(0).get("meioId")).isNotNull();

        var corpo = lote(conta, leitura, List.of(
                lancar(itens.get(0), gasto), lancar(itens.get(1), null), lancar(itens.get(2), null)));
        var feito = efetivar(sessao, corpo);

        assertThat(feito.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(feito.getBody()).containsEntry("aberturaRedefinida", true)
                .containsEntry("saldoDoSistema", 115100);
        assertThat(saldoDe(sessao, conta)).isEqualTo(115100);

        var releitura = ler(sessao, conta, arquivo).getBody();
        assertThat(releitura.get("abertura")).isNull();
        assertThat(itens(releitura)).extracting(i -> i.get("estado")).containsOnly("JA_IMPORTADA");
        assertThat(efetivar(sessao, corpo).getBody()).containsEntry("codigo", "LINHA_JA_LANCADA");

        byte[] janeiro = OfxFicticio.vazio().periodo("20260101", "20260131")
                .com("DEBIT", "20260103", "-1.00", "c", "Banca").saldo("1150.00").daConta();
        var seguinte = ler(sessao, conta, janeiro).getBody();
        assertThat(seguinte.get("abertura")).isNull();
        assertThat((Map<String, Object>) seguinte.get("saldos"))
                .containsEntry("inicialDoBanco", 115100).containsEntry("inicialDoSistema", 115100);

        byte[] novembro = OfxFicticio.vazio().periodo("20251101", "20251130")
                .com("DEBIT", "20251103", "-10.00", "d", "Transferência enviada pelo Pix - FEIRA")
                .saldo("1200.00").daConta();
        var anterior = ler(sessao, conta, novembro).getBody();
        assertThat((Map<String, Object>) anterior.get("abertura"))
                .containsEntry("dia", "2025-10-31").containsEntry("saldo", 121000);
        assertThat(efetivar(sessao, lote(conta, anterior,
                List.of(lancar(itens(anterior).get(0), gasto)))).getBody())
                .containsEntry("saldoDoSistema", 120000);
        assertThat(saldoDe(sessao, conta)).isEqualTo(115100);
    }

    @Test
    void a_abertura_com_gasto_no_proprio_dia_fecha_com_o_extrato_que_comeca_no_dia_seguinte() {
        var sessao = novaSessao("diaseguinte");
        Integer conta = criarCorrente(sessao, "Roxa", 100000L);
        Integer gasto = criarCategoria(sessao, "Casa", "SAIDA");
        Integer abertura = (Integer) lancamentosDe(sessao, conta).getFirst().get("id");
        assertThat(troca(http().patch().uri(caminho(sessao, "/lancamentos/" + abertura))
                .body(Map.of("dataEvento", "2025-11-30")), sessao).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(troca(http().post().uri(caminho(sessao, "/lancamentos")).body(Map.of(
                "meioId", meioDe(sessao, conta, "DEBITO"), "categoriaId", gasto,
                "sentido", "SAIDA", "valor", 10000, "dataEvento", "2025-11-30",
                "descricao", "Mercado")), sessao).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var leitura = ler(sessao, conta, dezembro()
                .com("DEBIT", "20251205", "-100.00", "a", "Padaria")
                .saldo("800.00").daConta()).getBody();

        assertThat((Map<String, Object>) leitura.get("saldos"))
                .containsEntry("inicialDoBanco", 90000).containsEntry("inicialDoSistema", 90000);
        assertThat(leitura.get("abertura"))
                .as("o saldo do começo do dia menos o gasto do dia é o que o banco tinha à noite")
                .isNull();
    }

    @Test
    void holerite_e_boleto_ja_lancados_casam_sem_criar_lancamento() {
        var sessao = novaSessao("casar");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer salario = criarCategoria(sessao, "Salario", "ENTRADA");
        Integer casa = criarCategoria(sessao, "Casa", "SAIDA");
        String holerite = new IdentidadeDeHolerite(LocalDate.of(2025, 12, 15),
                YearMonth.of(2025, 12), 500000, 200000).digitos();
        lancarHolerite(sessao, holerite, "ENTRADA", meioDe(sessao, conta, "TED"), salario,
                Map.of("linha", 1, "descricao", "Base", "valor", 500000));
        lancarHolerite(sessao, holerite, "SAIDA", meioDe(sessao, conta, "TED"), casa,
                Map.of("linha", 2, "descricao", "IR", "valor", 200000));
        assertThat(troca(http().post().uri(caminho(sessao, "/importacoes/lancamentos")).body(Map.of(
                "tipo", "BOLETO_CONDOMINIO_NEON", "meioId", meioDe(sessao, conta, "BOLETO"),
                "itens", List.of(
                        Map.of("documento", BOLETO, "linha", 1, "descricao", "Gas",
                                "valor", 8000, "categoriaId", casa),
                        Map.of("documento", BOLETO, "linha", 2, "descricao", "Agua",
                                "valor", 50000, "categoriaId", casa)))), sessao)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
        int antes = lancamentosDe(sessao, conta).size();

        var leitura = ler(sessao, conta, dezembro()
                .com("CREDIT", "20251215", "3000.00", "s", "Transferência Recebida - EMPRESA")
                .com("DEBIT", "20251217", "-580.00", "b", "Pagamento de boleto efetuado - PREDIO")
                .saldo("2420.00").daConta()).getBody();

        var itens = itens(leitura);
        var salarioCasado = (Map<String, Object>) itens.get(0).get("casamento");
        var boletoCasado = (Map<String, Object>) itens.get(1).get("casamento");
        assertThat(salarioCasado).containsEntry("tipo", "HOLERITE").containsEntry("lancado", 300000);
        assertThat(boletoCasado).containsEntry("tipo", "BOLETO").containsEntry("lancado", -58000);
        assertThat((List<?>) boletoCasado.get("lancamentoIds")).hasSize(2);

        var trocado = casar(itens.get(0));
        trocado.put("lancamentoIds", boletoCasado.get("lancamentoIds"));
        assertThat(efetivar(sessao, lote(conta, leitura, List.of(trocado))).getBody())
                .containsEntry("codigo", "CASAMENTO_INVALIDO");

        var feito = efetivar(sessao, lote(conta, leitura,
                List.of(casar(itens.get(0)), casar(itens.get(1)))));
        assertThat(feito.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(feito.getBody()).containsEntry("saldoDoSistema", 242000);
        assertThat(lancamentosDe(sessao, conta)).hasSize(antes);
    }

    @Test
    void transferencia_cria_o_par_o_outro_banco_casa_e_excluir_devolve_a_linha() {
        var sessao = novaSessao("transferir");
        Integer roxa = criarCorrente(sessao, "Roxa", 0L);
        Integer laranja = criarCorrente(sessao, "Laranja", 0L);
        byte[] daRoxa = dezembro()
                .com("DEBIT", "20251216", "-500.00", "t", "Transferência enviada pelo Pix - EU MESMO")
                .com("DEBIT", "20251217", "-7.00", "i", "Transferência enviada pelo Pix - CAFE")
                .saldo("-507.00").daConta();
        var leitura = ler(sessao, roxa, daRoxa).getBody();
        var itens = itens(leitura);

        assertThat(rascunho(sessao, roxa, itens.get(0), "TRANSFERIR", Map.of("outraContaId", laranja))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((Map<String, Object>) itens(ler(sessao, roxa, daRoxa).getBody()).get(0)
                .get("rascunho")).containsEntry("decisao", "TRANSFERIR")
                .containsEntry("outraContaId", laranja);

        var transferencia = base(itens.get(0), "TRANSFERIR");
        transferencia.put("outraContaId", laranja);
        var corpo = lote(roxa, leitura, List.of(transferencia));
        corpo.put("ignoradas", List.of(itens.get(1).get("chave")));
        var feito = efetivar(sessao, corpo);
        assertThat(feito.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(saldoDe(sessao, roxa)).isEqualTo(-50000);
        assertThat(saldoDe(sessao, laranja)).isEqualTo(50000);
        assertThat(itens(ler(sessao, roxa, daRoxa).getBody())).extracting(i -> i.get("estado"))
                .containsExactly("JA_IMPORTADA", "IGNORADA");

        var daLaranja = ler(sessao, laranja, dezembro()
                .com("CREDIT", "20251216", "500.00", "z", "PIX RECEBIDO").saldo("500.00").daConta())
                .getBody();
        assertThat((Map<String, Object>) itens(daLaranja).get(0).get("casamento"))
                .containsEntry("tipo", "LANCAMENTO");
        assertThat(efetivar(sessao, lote(laranja, daLaranja,
                List.of(casar(itens(daLaranja).get(0))))).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(saldoDe(sessao, laranja)).isEqualTo(50000);

        Object lado = ((List<?>) ((List<Map<String, Object>>) feito.getBody().get("itens")).get(0)
                .get("lancamentoIds")).get(0);
        troca(http().delete().uri(caminho(sessao, "/lancamentos/" + lado)), sessao);
        assertThat(itens(ler(sessao, roxa, daRoxa).getBody())).extracting(i -> i.get("estado"))
                .containsExactly("ABERTA", "IGNORADA");
        assertThat(efetivar(sessao, corpo("ignoradas", roxa, leitura, List.of(
                (String) itens.get(0).get("chave")))).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void pagamento_de_fatura_espera_a_fatura_e_casa_na_releitura() {
        var sessao = novaSessao("fatura");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        Integer cartao = criarCartao(sessao, conta);
        CicloDaFatura ciclo = new CicloDaFatura(18, 7);
        YearMonth anterior = ciclo.competenciaCorrenteEm(
                LocalDate.now(ZoneId.of("America/Sao_Paulo"))).minusMonths(1);
        LocalDate vencimento = ciclo.vencimentoDe(anterior);
        LocalDate inicio = ciclo.fechamentoDe(anterior.minusMonths(1));
        byte[] extrato = OfxFicticio.vazio()
                .periodo(vencimento.minusDays(6).format(OFX), vencimento.format(OFX))
                .com("DEBIT", vencimento.minusDays(5).format(OFX), "-120.00", "p", "Pagamento de fatura")
                .saldo("0.00").daConta();

        var antes = ler(sessao, conta, extrato).getBody();
        assertThat(itens(antes).get(0)).containsEntry("tipo", "PAGAMENTO_DE_FATURA")
                .containsEntry("casamento", null);
        var comoGasto = base(itens(antes).get(0), "LANCAR");
        comoGasto.put("meioId", meioDe(sessao, conta, "PIX"));
        assertThat(efetivar(sessao, lote(conta, antes, List.of(comoGasto))).getStatusCode().value())
                .isEqualTo(422);

        byte[] fatura = OfxFicticio.vazio()
                .periodo(inicio.format(OFX), ciclo.fechamentoDe(anterior).format(OFX))
                .com("DEBIT", inicio.plusDays(2).format(OFX), "-100.00", "d", "Mercado")
                .saldo("-100.00").bytes(StandardCharsets.UTF_8);
        var linha = itens(enviar(sessao, "/importacoes/faturas-ofx/leituras", cartao, fatura)
                .getBody()).get(0);
        assertThat(troca(http().post().uri(caminho(sessao, "/importacoes/faturas-ofx/lancamentos"))
                .body(Map.of("contaId", cartao, "meioId", meioDe(sessao, cartao, "CREDITO"),
                        "competencia", anterior.toString(),
                        "pagamento", Map.of("contaId", conta, "data", vencimento.toString()),
                        "itens", List.of(Map.of("chave", linha.get("chave"), "data", linha.get("data"),
                                "descricao", "Mercado", "valor", linha.get("valor"))))), sessao)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var depois = ler(sessao, conta, extrato).getBody();
        assertThat((Map<String, Object>) itens(depois).get(0).get("casamento"))
                .containsEntry("tipo", "PAGAMENTO_DE_FATURA").containsEntry("lancado", -10000);
        assertThat(efetivar(sessao, lote(conta, depois, List.of(casar(itens(depois).get(0)))))
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void so_conta_corrente_le_extrato_e_outro_ambiente_nao_ve_a_conta() {
        var sessao = novaSessao("borda");
        var outra = novaSessao("vizinha");
        Integer conta = criarCorrente(sessao, "Roxa", 0L);
        byte[] arquivo = dezembro().com("DEBIT", "20251205", "-1.00", "a", "X").saldo("0").daConta();

        assertThat(ler(sessao, criarCartao(sessao, conta), arquivo).getBody())
                .containsEntry("codigo", "CONTA_NAO_E_CORRENTE");
        assertThat(ler(outra, conta, arquivo).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ler(sessao, conta, OfxFicticio.padrao().bytes(StandardCharsets.UTF_8)).getBody())
                .containsEntry("codigo", "DOCUMENTO_DE_OUTRO_TIPO");
        assertThat(ler(sessao, conta, "nada".getBytes(StandardCharsets.UTF_8)).getBody())
                .containsEntry("codigo", "OFX_INVALIDO");
    }

    private static List<Map<String, Object>> itens(Map<String, Object> leitura) {
        return (List<Map<String, Object>>) leitura.get("itens");
    }

    private static Map<String, Object> base(Map<String, Object> lido, String decisao) {
        Map<String, Object> item = new HashMap<>();
        for (String campo : List.of("chave", "data", "descricao", "valor", "tipo", "meioId")) {
            item.put(campo, lido.get(campo));
        }
        item.put("decisao", decisao);
        return item;
    }

    private static Map<String, Object> lancar(Map<String, Object> lido, Integer categoria) {
        var item = base(lido, "LANCAR");
        item.put("categoriaId", categoria);
        return item;
    }

    private static Map<String, Object> casar(Map<String, Object> lido) {
        var item = base(lido, "CASAR");
        item.put("lancamentoIds", ((Map<String, Object>) lido.get("casamento")).get("lancamentoIds"));
        return item;
    }

    private static Map<String, Object> lote(Integer conta, Map<String, Object> leitura,
            List<Map<String, Object>> itens) {
        var periodo = (Map<String, Object>) leitura.get("periodo");
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("contaId", conta);
        corpo.put("de", periodo.get("de"));
        corpo.put("ate", periodo.get("ate"));
        corpo.put("saldoInicial", ((Map<String, Object>) leitura.get("saldos")).get("inicialDoBanco"));
        corpo.put("redefinirAbertura", leitura.get("abertura") != null);
        corpo.put("itens", new ArrayList<>(itens));
        return corpo;
    }

    private static Map<String, Object> corpo(String campo, Integer conta,
            Map<String, Object> leitura, List<String> chaves) {
        var corpo = lote(conta, leitura, List.of());
        corpo.put("redefinirAbertura", false);
        corpo.put(campo, chaves);
        return corpo;
    }

    private ResponseEntity<Map<String, Object>> ler(Sessao sessao, Integer conta, byte[] bytes) {
        return enviar(sessao, "/importacoes/extratos-ofx/leituras", conta, bytes);
    }

    private ResponseEntity<Map<String, Object>> enviar(Sessao sessao, String rota, Integer conta,
            byte[] bytes) {
        LinkedMultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        partes.add("contaId", conta.toString());
        partes.add("perfil", "NUBANK");
        HttpHeaders doArquivo = new HttpHeaders();
        doArquivo.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        partes.add("arquivo", new HttpEntity<>(new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "extrato.ofx";
            }
        }, doArquivo));
        return troca(http().post().uri(caminho(sessao, rota))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(partes), sessao);
    }

    private ResponseEntity<Map<String, Object>> efetivar(Sessao sessao, Map<String, Object> corpo) {
        return troca(http().post().uri(caminho(sessao, "/importacoes/extratos-ofx/lancamentos"))
                .body(corpo), sessao);
    }

    private ResponseEntity<Map<String, Object>> rascunho(Sessao sessao, Integer conta,
            Map<String, Object> item, String acao, Map<String, Object> extra) {
        Map<String, Object> corpo = new HashMap<>(extra);
        corpo.put("contaId", conta);
        corpo.put("chaves", List.of(item.get("chave")));
        corpo.put("acao", acao);
        return troca(http().put().uri(caminho(sessao, "/importacoes/extratos-ofx/rascunho"))
                .body(corpo), sessao);
    }

    private void lancarHolerite(Sessao sessao, String documento, String sentido, Integer meio,
            Integer categoria, Map<String, Object> item) {
        Map<String, Object> linha = new HashMap<>(item);
        linha.put("documento", documento);
        linha.put("sentido", sentido);
        linha.put("meioId", meio);
        linha.put("categoriaId", categoria);
        assertThat(troca(http().post().uri(caminho(sessao, "/importacoes/holerites/lancamentos"))
                .body(Map.of("itens", List.of(linha))), sessao)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private List<Map<String, Object>> lancamentosDe(Sessao sessao, Integer conta) {
        return itens(troca(http().get().uri(caminho(sessao, "/lancamentos?contaId=" + conta)),
                sessao).getBody());
    }

    private int saldoDe(Sessao sessao, Integer conta) {
        return (Integer) itens(troca(http().get().uri(caminho(sessao, "/contas")), sessao).getBody())
                .stream().filter(c -> conta.equals(c.get("id"))).findFirst().orElseThrow()
                .get("saldoRealizadoCentavos");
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
