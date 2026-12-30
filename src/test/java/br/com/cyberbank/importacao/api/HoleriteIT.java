package br.com.cyberbank.importacao.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.persistencia.BancoDeTeste;
import br.com.cyberbank.importacao.persistencia.HoleriteFicticio;
import br.com.cyberbank.importacao.persistencia.PdfSintetico;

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
class HoleriteIT {

    private static final String DOCUMENTO =
            "20261130" + "202611" + "000000500000" + "000000275000";
    private static final String ADIANTAMENTO =
            "20261113" + "202611" + "000000200000" + "000000000000";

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
    @SuppressWarnings("unchecked")
    void a_leitura_devolve_descricao_e_valor_positivo_de_cada_linha_e_os_totais() {
        var sessao = novaSessao("leitura");

        var resposta = ler(sessao, pdfDoHolerite());

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resposta.getBody())
                .containsEntry("documento", DOCUMENTO)
                .containsEntry("referencia", "11/2026")
                .containsEntry("dataPagamento", "2026-11-30")
                .containsEntry("totalVencimentos", 500000)
                .containsEntry("totalDescontos", 275000)
                .containsEntry("liquido", 225000)
                .containsEntry("valorJaLancado", 0);
        assertThat((List<Map<String, Object>>) resposta.getBody().get("itens"))
                .extracting(item -> item.get("linha"), item -> item.get("codigo"),
                        item -> item.get("descricao"), item -> item.get("valor"))
                .containsExactly(
                        tuple(1, "0010", "Salário Base", 500000),
                        tuple(2, "2821", "Adiant Quinzenal", 200000),
                        tuple(3, "5500", "IR Retido", 30000),
                        tuple(4, "5560", "INSS", 45000));
    }

    @Test
    @SuppressWarnings("unchecked")
    void o_usuario_lanca_entrada_e_saida_em_lotes_separados_com_o_meio_que_escolheu() {
        var sessao = novaSessao("lotes");
        Integer conta = criarConta(sessao, "Corrente", "CORRENTE", List.of("TED", "DESCONTO_EM_FOLHA"));
        Integer ted = meioDa(sessao, conta, "TED");
        Integer folha = meioDa(sessao, conta, "DESCONTO_EM_FOLHA");
        Integer salario = criarCategoria(sessao, "Salário", "ENTRADA");
        Integer impostos = criarCategoria(sessao, "Impostos", "SAIDA");

        var entrada = salvar(sessao, "ENTRADA", ted, salario,
                List.of(item(1, "Salário de novembro", 500000)));
        var saida = salvar(sessao, "SAIDA", folha, impostos,
                List.of(item(3, "IR Retido", 30000), item(4, "INSS", 45000)));

        assertThat(entrada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(saida.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat((List<Map<String, Object>>) entrada.getBody().get("itens")).singleElement()
                .satisfies(lancado -> assertThat(lancado)
                        .containsEntry("sentido", "ENTRADA")
                        .containsEntry("valor", 500000)
                        .containsEntry("dataEvento", "2026-11-30"));
        var descontos = (List<Map<String, Object>>) saida.getBody().get("itens");
        assertThat(descontos).hasSize(2)
                .allSatisfy(lancado -> assertThat(lancado).containsEntry("sentido", "SAIDA"));

        var detalhe = troca(http().get().uri(caminho(sessao,
                "/lancamentos/" + descontos.get(0).get("lancamentoId"))), sessao).getBody();
        assertThat(detalhe).containsEntry("descricao", "IR Retido");
        assertThat((Map<String, Object>) detalhe.get("meio"))
                .containsEntry("tipo", "DESCONTO_EM_FOLHA");

        var releitura = ler(sessao, pdfDoHolerite()).getBody();
        assertThat((List<Map<String, Object>>) releitura.get("itens"))
                .extracting(item -> item.get("linha"))
                .containsExactly(2);
        assertThat(releitura).containsEntry("valorJaLancado", 575000);
    }

    @Test
    @SuppressWarnings("unchecked")
    void varios_holerites_entram_num_lote_so_cada_linha_com_sentido_meio_e_data_do_seu_documento() {
        var sessao = novaSessao("variosholerites");
        Integer conta = criarConta(sessao, "Corrente", "CORRENTE", List.of("TED", "DESCONTO_EM_FOLHA"));
        Integer ted = meioDa(sessao, conta, "TED");
        Integer folha = meioDa(sessao, conta, "DESCONTO_EM_FOLHA");
        Integer salario = criarCategoria(sessao, "Salário", "ENTRADA");
        Integer impostos = criarCategoria(sessao, "Impostos", "SAIDA");

        var resposta = lancar(sessao, List.of(
                linha(ADIANTAMENTO, 1, "Adiantamento", 200000, "ENTRADA", salario, ted),
                linha(DOCUMENTO, 1, "Salário Base", 500000, "ENTRADA", salario, ted),
                linha(DOCUMENTO, 2, "Adiant Quinzenal", 200000, "SAIDA", impostos, folha)));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat((List<Map<String, Object>>) resposta.getBody().get("itens"))
                .extracting(item -> item.get("documento"), item -> item.get("linha"),
                        item -> item.get("sentido"), item -> item.get("dataEvento"))
                .containsExactly(
                        tuple(ADIANTAMENTO, 1, "ENTRADA", "2026-11-13"),
                        tuple(DOCUMENTO, 1, "ENTRADA", "2026-11-30"),
                        tuple(DOCUMENTO, 2, "SAIDA", "2026-11-30"));
        assertThat(contarLancamentosDoMeio(sessao, ted)).isEqualTo(2);
        assertThat(contarLancamentosDoMeio(sessao, folha)).isEqualTo(1);
    }

    @Test
    void entradas_que_passam_dos_vencimentos_de_um_holerite_recusam_o_lote_inteiro() {
        var sessao = novaSessao("naoconfere");
        Integer ted = meioDa(sessao, criarConta(sessao, "Corrente", "CORRENTE",
                List.of("TED")), "TED");
        Integer salario = criarCategoria(sessao, "Salário", "ENTRADA");

        var resposta = lancar(sessao, List.of(
                linha(ADIANTAMENTO, 1, "Adiantamento", 200000, "ENTRADA", salario, ted),
                linha(DOCUMENTO, 1, "Salário Base", 500000, "ENTRADA", salario, ted),
                linha(DOCUMENTO, 2, "Adiant Quinzenal", 200000, "ENTRADA", salario, ted)));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "SENTIDO_NAO_CONFERE");
        assertThat(contarLancamentosDoMeio(sessao, ted)).isZero();
    }

    @Test
    void a_mesma_linha_nao_vira_dois_lancamentos_e_o_lote_e_tudo_ou_nada() {
        var sessao = novaSessao("duplicar");
        Integer folha = meioDa(sessao, criarConta(sessao, "Corrente", "CORRENTE",
                List.of("DESCONTO_EM_FOLHA")), "DESCONTO_EM_FOLHA");
        Integer impostos = criarCategoria(sessao, "Impostos", "SAIDA");

        assertThat(salvar(sessao, "SAIDA", folha, impostos, List.of(item(3, "IR", 30000)))
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var repetido = salvar(sessao, "SAIDA", folha, impostos,
                List.of(item(4, "INSS", 45000), item(3, "IR com outro nome", 30000)));

        assertThat(repetido.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(repetido.getBody()).containsEntry("codigo", "LINHA_JA_LANCADA");
        assertThat(contarLancamentosDoMeio(sessao, folha)).isEqualTo(1);
    }

    @Test
    void meio_que_nao_move_conta_corrente_e_recusado() {
        var sessao = novaSessao("carteira");
        Integer dinheiro = meioDa(sessao, criarConta(sessao, "Carteira", "CARTEIRA",
                List.of("DINHEIRO")), "DINHEIRO");
        Integer impostos = criarCategoria(sessao, "Impostos", "SAIDA");

        var resposta = salvar(sessao, "SAIDA", dinheiro, impostos, List.of(item(3, "IR", 30000)));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resposta.getBody()).containsEntry("codigo", "MEIO_FORA_DA_CONTA_CORRENTE");
    }

    @Test
    void categoria_do_outro_sentido_e_recusada() {
        var sessao = novaSessao("outrosentido");
        Integer folha = meioDa(sessao, criarConta(sessao, "Corrente", "CORRENTE",
                List.of("DESCONTO_EM_FOLHA")), "DESCONTO_EM_FOLHA");
        Integer salario = criarCategoria(sessao, "Salário", "ENTRADA");

        var resposta = salvar(sessao, "SAIDA", folha, salario, List.of(item(3, "IR", 30000)));

        assertThat(resposta.getStatusCode().is4xxClientError()).isTrue();
        assertThat(resposta.getBody()).containsEntry("codigo", "CATEGORIA_DE_OUTRO_SENTIDO");
    }

    @Test
    void sem_sentido_e_validacao_e_sentido_desconhecido_e_corpo_invalido() {
        var sessao = novaSessao("semsentido");
        Integer folha = meioDa(sessao, criarConta(sessao, "Corrente", "CORRENTE",
                List.of("DESCONTO_EM_FOLHA")), "DESCONTO_EM_FOLHA");
        Integer impostos = criarCategoria(sessao, "Impostos", "SAIDA");

        var ausente = salvar(sessao, null, folha, impostos, List.of(item(3, "IR", 30000)));
        assertThat(ausente.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(ausente.getBody().get("erros").toString()).contains("sentido");

        var desconhecido = salvar(sessao, "TALVEZ", folha, impostos, List.of(item(3, "IR", 30000)));
        assertThat(desconhecido.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(desconhecido.getBody()).containsEntry("codigo", "CORPO_INVALIDO");
    }

    @Test
    void holerite_cuja_soma_nao_fecha_e_recusado_sem_itens() {
        var sessao = novaSessao("naofecha");
        byte[] pdf = PdfSintetico.comTexto(holerite().comItens(List.of(
                "0010 Salário Base 200 5.000,00"),
                "TOTAIS 5.000,00 2.750,00 2.250,00").linhas());

        var resposta = ler(sessao, pdf);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody())
                .containsEntry("codigo", "COMPOSICAO_NAO_CONFERE")
                .doesNotContainKey("itens");
    }

    @Test
    void arquivo_que_nao_e_pdf_e_envio_que_nao_e_multipart_sao_arquivo_invalido() {
        var sessao = novaSessao("naopdf");

        var naoPdf = ler(sessao, "<html></html>".getBytes(StandardCharsets.UTF_8));
        assertThat(naoPdf.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");

        var json = troca(http().post().uri(caminho(sessao, "/importacoes/holerites/leituras"))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("x", 1)), sessao);
        assertThat(json.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(json.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");
    }

    @Test
    void ler_sem_sessao_e_nao_autenticado() {
        var resposta = http().post().uri("/api/v1/ambientes/1/importacoes/holerites/leituras")
                .retrieve().toBodilessEntity();

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void o_endpoint_do_boleto_nao_le_holerite() {
        var sessao = novaSessao("pelaportadoboleto");
        LinkedMultiValueMap<String, Object> corpo = new LinkedMultiValueMap<>();
        corpo.add("tipo", "HOLERITE");
        corpo.add("contaId", contaDaLeitura(sessao).toString());
        corpo.add("arquivo", arquivo(pdfDoHolerite()));

        var resposta = troca(http().post().uri(caminho(sessao, "/importacoes/leituras"))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo), sessao);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "DOCUMENTO_DE_OUTRO_TIPO");
    }

    private static HoleriteFicticio holerite() {
        return HoleriteFicticio.padrao()
                .comReferencia("30/novembro/2026 000 0000 00000-0")
                .comPagamento("30/11/2026 5.000,00/MÊS");
    }

    private static byte[] pdfDoHolerite() {
        return PdfSintetico.comTexto(holerite().linhas());
    }

    private static Map<String, Object> item(int linha, String descricao, int valor) {
        return Map.of("linha", linha, "descricao", descricao, "valor", valor);
    }

    private static HttpEntity<ByteArrayResource> arquivo(byte[] bytes) {
        HttpHeaders cabecalhoDoArquivo = new HttpHeaders();
        cabecalhoDoArquivo.setContentType(MediaType.APPLICATION_PDF);
        return new HttpEntity<>(new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "holerite.pdf";
            }
        }, cabecalhoDoArquivo);
    }

    private ResponseEntity<Map<String, Object>> ler(Sessao sessao, byte[] bytes) {
        LinkedMultiValueMap<String, Object> corpo = new LinkedMultiValueMap<>();
        corpo.add("arquivo", arquivo(bytes));
        corpo.add("contaId", contaDaLeitura(sessao).toString());
        return troca(http().post().uri(caminho(sessao, "/importacoes/holerites/leituras"))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo), sessao);
    }

    private ResponseEntity<Map<String, Object>> salvar(Sessao sessao, String sentido,
            Integer meioId, Integer categoriaId, List<Map<String, Object>> itens) {
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (Map<String, Object> item : itens) {
            Map<String, Object> linha = new HashMap<>(item);
            linha.put("documento", DOCUMENTO);
            linha.put("sentido", sentido);
            linha.put("meioId", meioId);
            linha.put("categoriaId", categoriaId);
            linhas.add(linha);
        }
        return lancar(sessao, linhas);
    }

    private static Map<String, Object> linha(String documento, int linha, String descricao,
            int valor, String sentido, Integer categoriaId, Integer meioId) {
        return Map.of("documento", documento, "linha", linha, "descricao", descricao,
                "valor", valor, "sentido", sentido, "categoriaId", categoriaId, "meioId", meioId);
    }

    private ResponseEntity<Map<String, Object>> lancar(Sessao sessao,
            List<Map<String, Object>> linhas) {
        return troca(http().post().uri(caminho(sessao, "/importacoes/holerites/lancamentos"))
                .body(Map.of("itens", linhas)), sessao);
    }

    @SuppressWarnings("unchecked")
    private long contarLancamentosDoMeio(Sessao sessao, Integer meioId) {
        var itens = (List<Map<String, Object>>) troca(http().get()
                .uri(caminho(sessao, "/lancamentos")), sessao).getBody().get("itens");
        return itens.stream().filter(lancamento -> meioId.equals(lancamento.get("meioId"))).count();
    }

    @SuppressWarnings("unchecked")
    private Integer contaDaLeitura(Sessao sessao) {
        var contas = (List<Map<String, Object>>) troca(
                http().get().uri(caminho(sessao, "/contas")), sessao).getBody().get("itens");
        return contas.stream().filter(conta -> "CORRENTE".equals(conta.get("tipo")))
                .map(conta -> (Integer) conta.get("id"))
                .findFirst().orElseGet(() -> criarConta(sessao, "Da leitura", "CORRENTE", List.of("TED")));
    }

    private record Sessao(Integer ambienteId, String cookie) {
    }

    private Integer criarConta(Sessao sessao, String nome, String tipo, List<String> meios) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", nome, "tipo", tipo,
                "meios", meios));
        corpo.put("saldoInicial", 0L);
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
