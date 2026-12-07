package br.com.cyberbank.lancamento.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.persistencia.BancoDeTeste;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PainelIT {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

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

    @Test
    void o_credito_conta_no_mes_da_fatura_e_a_home_concorda_com_o_painel() {
        var sessao = novaSessao("painel-credito");
        LocalDate hoje = LocalDate.now(BRASILIA);
        YearMonth corrente = YearMonth.from(hoje);
        YearMonth seguinte = corrente.plusMonths(1);

        Integer nubank = criarConta(sessao, "Nubank", "CORRENTE", 1000000L, List.of("PIX"));
        Integer pix = meioDa(sessao, nubank, "PIX");
        Integer cartao = criarCartao(sessao, "UltraVioleta", 1, 1);
        Integer credito = meioDa(sessao, cartao, "CREDITO");

        Integer mercado = criarCategoria(sessao, "Mercado", "SAIDA");
        Integer lazer = criarCategoria(sessao, "Lazer", "SAIDA");
        Integer salario = criarCategoria(sessao, "Salário", "ENTRADA");

        Integer geladeira = lancar(sessao, credito, mercado, "SAIDA", 50000, hoje, "Geladeira");
        lancar(sessao, pix, lazer, "SAIDA", 10000, hoje, "Cinema");
        lancar(sessao, pix, salario, "ENTRADA", 300000, hoje, "Salário");

        var resposta = painel(sessao, "?de=" + corrente + "&ate=" + seguinte);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        var corpo = resposta.getBody();

        List<Map<String, Object>> meses = lista(corpo, "meses");
        assertThat(meses).extracting(mes -> mes.get("mes"))
                .containsExactly(corrente.toString(), seguinte.toString());
        assertThat(meses.get(0)).containsEntry("emCurso", true);
        assertThat(centavos(meses.get(0), "saiuCentavos"))
                .as("a compra no crédito fecha depois de hoje: ela conta no mês da fatura")
                .isEqualTo(10000);
        assertThat(centavos(meses.get(1), "saiuCentavos")).isEqualTo(50000);
        assertThat(centavos(meses.get(0), "entrouCentavos")).isEqualTo(300000);
        assertThat(meses.get(1).get("patrimonioNoFimCentavos"))
                .as("o Painel não projeta: mês no futuro não tem saldo")
                .isNull();
        assertThat(centavos(meses.get(0), "patrimonioNoFimCentavos"))
                .as("1.000.000 + 300.000 − 10.000 no Nubank, − 50.000 de dívida no cartão")
                .isEqualTo(1240000);

        var resumoDeste = resumo(sessao, corrente.toString()).getBody();
        var resumoDoSeguinte = resumo(sessao, seguinte.toString()).getBody();
        assertThat(centavos(resumoDeste, "saiuNoMesCentavos"))
                .as("a Home e o Painel usam a mesma competência")
                .isEqualTo(centavos(meses.get(0), "saiuCentavos"));
        assertThat(centavos(resumoDoSeguinte, "saiuNoMesCentavos")).isEqualTo(50000);
        assertThat(centavos(resumoDeste, "patrimonioCentavos"))
                .isEqualTo(centavos(meses.get(0), "patrimonioNoFimCentavos"));

        List<Map<String, Object>> categorias = lista(corpo, "categorias");
        assertThat(categorias).extracting(linha -> linha.get("nome"))
                .containsExactly("Mercado", "Lazer");
        assertThat(categorias.get(0).get("porMes")).isEqualTo(List.of(0, 50000));
        assertThat(categorias.get(1).get("porMes")).isEqualTo(List.of(10000, 0));

        List<Map<String, Object>> maiores = lista(corpo, "maiores");
        assertThat(maiores.get(0))
                .containsEntry("id", geladeira)
                .containsEntry("competencia", seguinte.toString());

        Map<String, Object> totais = mapa(corpo, "totais");
        assertThat(centavos(totais, "saiuCentavos")).isEqualTo(60000);
        assertThat(centavos(totais, "sobrouCentavos")).isEqualTo(240000);
        assertThat(centavos(totais, "patrimonioNoFimCentavos"))
                .as("o fim do período é o último mês com saldo: o futuro não conta")
                .isEqualTo(1240000);
        assertThat(centavos(totais, "patrimonioVariacaoCentavos"))
                .as("o ambiente nasceu neste mês: antes dele, patrimônio zero")
                .isEqualTo(1240000);
    }

    @Test
    void o_extrato_filtrado_mostra_o_que_a_celula_do_painel_somou() {
        var sessao = novaSessao("painel-extrato");
        LocalDate hoje = LocalDate.now(BRASILIA);
        YearMonth corrente = YearMonth.from(hoje);
        YearMonth seguinte = corrente.plusMonths(1);

        Integer nubank = criarConta(sessao, "Nubank", "CORRENTE", 1000000L, List.of("PIX"));
        Integer pix = meioDa(sessao, nubank, "PIX");
        Integer cartao = criarCartao(sessao, "UltraVioleta", 1, 1);
        Integer credito = meioDa(sessao, cartao, "CREDITO");
        Integer mercado = criarCategoria(sessao, "Mercado", "SAIDA");
        Integer feira = criarSubcategoria(sessao, "Feira", mercado);
        Integer padaria = criarSubcategoria(sessao, "Padaria", mercado);
        Integer lazer = criarCategoria(sessao, "Lazer", "SAIDA");

        Integer noCredito = lancar(sessao, credito, feira, "SAIDA", 50000, hoje, "Feira grande");
        Integer noPix = lancar(sessao, pix, padaria, "SAIDA", 8000, hoje, "Pão");
        lancar(sessao, pix, lazer, "SAIDA", 10000, hoje, "Cinema");

        assertThat(idsDoExtrato(sessao, "?categoriaId=" + mercado + "&de=" + corrente))
                .as("as filhas entram pela raiz; a compra no crédito é do mês da fatura")
                .containsExactly(noPix);
        assertThat(idsDoExtrato(sessao, "?categoriaId=" + mercado + "&ate=" + seguinte))
                .containsExactly(noCredito);
        assertThat(idsDoExtrato(sessao, "?categoriaId=" + mercado
                + "&de=" + corrente + "&ate=" + seguinte))
                .containsExactlyInAnyOrder(noCredito, noPix);

        var invertido = troca(http().get().uri(caminho(sessao,
                "/lancamentos?de=" + seguinte + "&ate=" + corrente)), sessao);
        assertThat(invertido.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @SuppressWarnings("unchecked")
    private List<Integer> idsDoExtrato(Sessao sessao, String consulta) {
        var resposta = troca(http().get().uri(caminho(sessao, "/lancamentos" + consulta)), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((List<Map<String, Object>>) resposta.getBody().get("itens")).stream()
                .map(item -> (Integer) item.get("id"))
                .toList();
    }

    private Integer criarSubcategoria(Sessao sessao, String nome, Integer paiId) {
        var resposta = troca(http().post().uri(caminho(sessao, "/categorias"))
                .body(Map.of("nome", nome, "paiId", paiId)), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    @Test
    void o_padrao_sao_doze_meses_ate_o_corrente_com_foco_no_ultimo_mes_fechado() {
        var sessao = novaSessao("painel-padrao");
        YearMonth corrente = YearMonth.from(LocalDate.now(BRASILIA));
        criarConta(sessao, "Nubank", "CORRENTE", 100000L, List.of("PIX"));

        var corpo = painel(sessao, "").getBody();

        assertThat(corpo).containsEntry("ate", corrente.toString())
                .containsEntry("de", corrente.minusMonths(11).toString())
                .containsEntry("foco", corrente.minusMonths(1).toString());
        assertThat(lista(corpo, "meses")).hasSize(12);
        Map<String, Object> comparacao = mapa(corpo, "comparacao");
        assertThat(comparacao).containsEntry("compara", false);
        assertThat(lista(comparacao, "linhas")).isEmpty();
    }

    @Test
    void periodo_invertido_longo_demais_ou_foco_fora_e_recusado() {
        var sessao = novaSessao("painel-validacao");

        for (String consulta : List.of("?de=2026-05&ate=2026-01",
                "?de=2023-01&ate=2026-01",
                "?de=2026-01&ate=2026-06&foco=2026-07",
                "?ate=dezembro")) {
            var resposta = painel(sessao, consulta);
            assertThat(resposta.getStatusCode()).as(consulta)
                    .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
            assertThat(resposta.getBody()).containsEntry("codigo", "VALIDACAO");
        }

        assertThat(painel(sessao, "?de=2023-02&ate=2026-01").getStatusCode())
                .as("36 meses é o teto, e cabe")
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void painel_de_outro_ambiente_responde_como_inexistente() {
        var dona = novaSessao("dona-do-painel");
        var curioso = novaSessao("curioso-do-painel");

        var resposta = troca(http().get()
                .uri("/api/v1/ambientes/" + dona.ambienteId() + "/relatorios/painel"), curioso);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private ResponseEntity<Map<String, Object>> painel(Sessao sessao, String consulta) {
        return troca(http().get().uri(caminho(sessao, "/relatorios/painel" + consulta)), sessao);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> lista(Map<String, Object> corpo, String campo) {
        return (List<Map<String, Object>>) corpo.get(campo);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mapa(Map<String, Object> corpo, String campo) {
        return (Map<String, Object>) corpo.get(campo);
    }

    private Integer criarCartao(Sessao sessao, String nome, int diaVencimento,
            int diasAntesFechamento) {
        var resposta = troca(http().post().uri(caminho(sessao, "/contas")).body(Map.of(
                "nome", nome, "tipo", "CARTAO",
                "diaVencimento", diaVencimento, "diasAntesFechamento", diasAntesFechamento,
                "limite", 1500000L, "cartoes", List.of("Físico ****1234"))), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private record Sessao(Integer ambienteId, String cookie) {
    }

    private long centavos(Map<String, Object> corpo, String campo) {
        return ((Number) corpo.get(campo)).longValue();
    }

    private ResponseEntity<Map<String, Object>> resumo(Sessao sessao, String mes) {
        return troca(http().get().uri(caminho(sessao, "/relatorios/resumo"
                + (mes == null ? "" : "?mes=" + mes))), sessao);
    }

    private Integer criarConta(Sessao sessao, String nome, String tipo, Long saldoInicial,
            List<String> meios) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", nome, "tipo", tipo, "meios", meios));
        corpo.put("saldoInicial", saldoInicial);
        var resposta = troca(http().post().uri(caminho(sessao, "/contas")).body(corpo), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    @SuppressWarnings("unchecked")
    private Integer meioDa(Sessao sessao, Integer contaId, String tipo) {
        var meios = (List<Map<String, Object>>) troca(
                http().get().uri(caminho(sessao, "/meios-de-pagamento")), sessao)
                .getBody().get("itens");
        return (Integer) meios.stream()
                .filter(m -> contaId.equals(m.get("contaId")) && tipo.equals(m.get("tipo")))
                .findFirst().orElseThrow().get("id");
    }

    private Integer criarCategoria(Sessao sessao, String nome, String sentido) {
        var resposta = troca(http().post().uri(caminho(sessao, "/categorias"))
                .body(Map.of("nome", nome, "sentido", sentido, "cor", "OCRE")), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private Integer lancar(Sessao sessao, Integer meioId, Integer categoriaId, String sentido,
            int valor, LocalDate dia, String descricao) {
        Map<String, Object> corpo = new HashMap<>(Map.of("meioId", meioId, "sentido", sentido,
                "valor", valor, "dataEvento", dia.toString(), "descricao", descricao));
        corpo.put("categoriaId", categoriaId);
        var resposta = troca(http().post().uri(caminho(sessao, "/lancamentos")).body(corpo), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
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
                .uri("/api/v1/ambientes")
                .header(HttpHeaders.COOKIE, cookie)
                .retrieve().toEntity(Map.class);

        List<Map<String, Object>> itens =
                (List<Map<String, Object>>) ambientes.getBody().get("itens");
        return new Sessao((Integer) itens.get(0).get("id"), cookie);
    }
}
