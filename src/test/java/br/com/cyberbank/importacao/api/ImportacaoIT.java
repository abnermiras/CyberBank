package br.com.cyberbank.importacao.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.cyberbank.comum.persistencia.BancoDeTeste;
import br.com.cyberbank.importacao.persistencia.BoletoFicticio;
import br.com.cyberbank.importacao.persistencia.PdfSintetico;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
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
class ImportacaoIT {

    private static final String NEON = "BOLETO_CONDOMINIO_NEON";
    private static final String DOCUMENTO = BoletoFicticio.LINHA_DIGITAVEL.replaceAll("\\D", "");
    private static final String DOCUMENTO_SEGUINTE =
            "23791234546789012345767890123457413310000058000";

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

    @Autowired
    private MultipartProperties upload;

    @Test
    void o_upload_nunca_passa_do_limite_em_que_iria_para_o_disco() {
        assertThat(upload.getMaxFileSize().toBytes()).isEqualTo(2L * 1024 * 1024);
        assertThat(upload.getFileSizeThreshold().toBytes())
                .as("abaixo do limiar o arquivo fica em memória; o maior aceito tem de caber nele")
                .isGreaterThan(upload.getMaxRequestSize().toBytes());
    }

    @Test
    @SuppressWarnings("unchecked")
    void a_leitura_devolve_cada_linha_da_composicao_como_item() {
        var sessao = novaSessao("leitura");

        var resposta = ler(sessao, NEON, pdfDoBoleto());

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        var corpo = resposta.getBody();
        assertThat(corpo)
                .containsEntry("tipo", NEON)
                .containsEntry("documento", DOCUMENTO)
                .containsEntry("competencia", "12/2025")
                .containsEntry("vencimento", "2025-12-19")
                .containsEntry("valor", 58000)
                .containsEntry("valorJaLancado", 0);
        assertThat((List<Map<String, Object>>) corpo.get("itens"))
                .extracting(item -> item.get("linha"), item -> item.get("grupo"),
                        item -> item.get("valor"))
                .containsExactly(
                        tuple(1, "Gás", 8000),
                        tuple(2, "Condomínio", 40000),
                        tuple(3, "Fundo de reserva", 2000),
                        tuple(4, "Tx.Leitura", 800),
                        tuple(5, "Água", 7200));
    }

    @Test
    @SuppressWarnings("unchecked")
    void salvar_cria_um_lancamento_por_item_e_a_linha_lancada_some_da_proxima_leitura() {
        var sessao = novaSessao("salvar");
        Integer conta = criarConta(sessao, "Corrente", List.of("PIX", "BOLETO"));
        Integer boleto = meioDa(sessao, conta, "BOLETO");
        Integer moradia = criarCategoria(sessao, "Moradia", "SAIDA");

        var salvo = salvar(sessao, boleto, moradia, List.of(
                item(2, "Condomínio de dezembro", 40000),
                item(3, "Fundo de reserva 12/2025", 2000)));

        assertThat(salvo.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var lancados = (List<Map<String, Object>>) salvo.getBody().get("itens");
        assertThat(lancados).hasSize(2).allSatisfy(lancado -> assertThat(lancado)
                .containsEntry("sentido", "SAIDA")
                .containsEntry("dataEvento", "2025-12-19")
                .containsEntry("situacao", "REALIZADO"));

        var detalhe = troca(http().get().uri(caminho(sessao,
                "/lancamentos/" + lancados.get(0).get("lancamentoId"))), sessao).getBody();
        assertThat(detalhe)
                .as("a descrição editada no grid é a que fica no lançamento")
                .containsEntry("descricao", "Condomínio de dezembro")
                .containsEntry("valor", 40000);
        assertThat((Map<String, Object>) detalhe.get("meio")).containsEntry("tipo", "BOLETO");

        var releitura = ler(sessao, NEON, pdfDoBoleto()).getBody();
        assertThat((List<Map<String, Object>>) releitura.get("itens"))
                .extracting(item -> item.get("linha"))
                .containsExactly(1, 4, 5);
        assertThat(releitura).containsEntry("valorJaLancado", 42000);
    }

    @Test
    void a_mesma_linha_nao_vira_dois_lancamentos() {
        var sessao = novaSessao("duplicar");
        Integer boleto = meioDa(sessao, criarConta(sessao, "Corrente", List.of("BOLETO")), "BOLETO");
        Integer moradia = criarCategoria(sessao, "Moradia", "SAIDA");

        assertThat(salvar(sessao, boleto, moradia, List.of(item(1, "Gás", 8000)))
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var repetido = salvar(sessao, boleto, moradia,
                List.of(item(4, "Taxa", 800), item(1, "Gás com outro nome", 8000)));

        assertThat(repetido.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(repetido.getBody()).containsEntry("codigo", "LINHA_JA_LANCADA");
        assertThat(contarLancamentosDoMeio(sessao, boleto))
                .as("o lote é tudo ou nada: a linha 4 também não entrou")
                .isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void varios_boletos_entram_de_uma_vez_cada_um_na_data_do_seu_vencimento() {
        var sessao = novaSessao("varios");
        Integer boleto = meioDa(sessao, criarConta(sessao, "Corrente", List.of("BOLETO")), "BOLETO");
        Integer moradia = criarCategoria(sessao, "Moradia", "SAIDA");

        var lancados = (List<Map<String, Object>>) salvar(sessao, boleto, moradia, List.of(
                item(2, "Condomínio 12/2025", 40000),
                itemDe(DOCUMENTO_SEGUINTE, 2, "Condomínio 01/2026", 40000)))
                .getBody().get("itens");

        assertThat(lancados)
                .extracting(item -> item.get("documento"), item -> item.get("dataEvento"))
                .containsExactly(
                        tuple(DOCUMENTO, "2025-12-19"),
                        tuple(DOCUMENTO_SEGUINTE, "2026-01-19"));

        var repetido = salvar(sessao, boleto, moradia, List.of(
                item(1, "Gás", 8000),
                itemDe(DOCUMENTO_SEGUINTE, 2, "Condomínio 01/2026", 40000)));

        assertThat(repetido.getBody()).containsEntry("codigo", "LINHA_JA_LANCADA");
        assertThat(contarLancamentosDoMeio(sessao, boleto))
                .as("a linha repetida de um boleto barra também as dos outros")
                .isEqualTo(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void excluir_o_lancamento_devolve_a_linha_ao_grid() {
        var sessao = novaSessao("excluir");
        Integer boleto = meioDa(sessao, criarConta(sessao, "Corrente", List.of("BOLETO")), "BOLETO");
        Integer moradia = criarCategoria(sessao, "Moradia", "SAIDA");

        var lancados = (List<Map<String, Object>>) salvar(sessao, boleto, moradia,
                List.of(item(5, "Água", 7200))).getBody().get("itens");

        assertThat(troca(http().delete().uri(caminho(sessao,
                "/lancamentos/" + lancados.get(0).get("lancamentoId"))), sessao)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat((List<Map<String, Object>>) ler(sessao, NEON, pdfDoBoleto()).getBody()
                .get("itens")).hasSize(5);
    }

    @Test
    @SuppressWarnings("unchecked")
    void linha_negativa_vira_entrada() {
        var sessao = novaSessao("credito");
        Integer boleto = meioDa(sessao, criarConta(sessao, "Corrente", List.of("BOLETO")), "BOLETO");
        Integer devolucao = criarCategoria(sessao, "Devolução", "ENTRADA");

        var lancados = (List<Map<String, Object>>) salvar(sessao, boleto, devolucao,
                List.of(item(6, "Desconto pontualidade", -1000))).getBody().get("itens");

        assertThat(lancados.get(0))
                .containsEntry("sentido", "ENTRADA")
                .containsEntry("valor", 1000);
    }

    @Test
    @SuppressWarnings("unchecked")
    void a_origem_e_de_cada_ambiente() {
        var quemPagou = novaSessao("pagou");
        var outra = novaSessao("outra");
        Integer boleto = meioDa(quemPagou,
                criarConta(quemPagou, "Corrente", List.of("BOLETO")), "BOLETO");
        Integer moradia = criarCategoria(quemPagou, "Moradia", "SAIDA");

        salvar(quemPagou, boleto, moradia, List.of(item(2, "Condomínio", 40000)));

        assertThat((List<Map<String, Object>>) ler(outra, NEON, pdfDoBoleto()).getBody()
                .get("itens"))
                .as("o mesmo boleto lido em outro ambiente não sabe o que o primeiro lançou")
                .hasSize(5);
    }

    @Test
    void salvar_em_meio_que_nao_e_boleto_e_recusado() {
        var sessao = novaSessao("naoboleto");
        Integer pix = meioDa(sessao, criarConta(sessao, "Corrente", List.of("PIX")), "PIX");
        Integer moradia = criarCategoria(sessao, "Moradia", "SAIDA");

        var resposta = salvar(sessao, pix, moradia, List.of(item(1, "Gás", 8000)));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resposta.getBody()).containsEntry("codigo", "MEIO_NAO_E_BOLETO");
    }

    @Test
    void salvar_sem_categoria_e_recusado_com_o_campo() {
        var sessao = novaSessao("semcategoria");
        Integer boleto = meioDa(sessao, criarConta(sessao, "Corrente", List.of("BOLETO")), "BOLETO");

        var resposta = salvar(sessao, boleto, null, List.of(item(1, "Gás", 8000)));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "VALIDACAO");
        assertThat(resposta.getBody().get("erros").toString()).contains("categoriaId");
    }

    @Test
    void arquivo_que_nao_e_pdf_e_recusado() {
        var sessao = novaSessao("naopdf");

        var resposta = ler(sessao, NEON, "<html></html>".getBytes(StandardCharsets.UTF_8));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");
    }

    @Test
    void arquivo_acima_de_dois_megabytes_e_recusado_na_borda() {
        var sessao = novaSessao("grande");
        byte[] grande = new byte[2 * 1024 * 1024 + 1024];
        Arrays.fill(grande, (byte) ' ');
        System.arraycopy("%PDF".getBytes(StandardCharsets.US_ASCII), 0, grande, 0, 4);

        var resposta = ler(sessao, NEON, grande);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");
    }

    @Test
    void envio_sem_arquivo_e_recusado() {
        var sessao = novaSessao("semarquivo");
        LinkedMultiValueMap<String, Object> corpo = new LinkedMultiValueMap<>();
        corpo.add("tipo", NEON);

        var resposta = troca(http().post().uri(caminho(sessao, "/importacoes/leituras"))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo), sessao);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");
    }

    @Test
    void envio_que_nao_e_multipart_e_arquivo_invalido() {
        var sessao = novaSessao("semmultipart");

        var resposta = troca(http().post().uri(caminho(sessao, "/importacoes/leituras"))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("tipo", NEON)), sessao);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody()).containsEntry("codigo", "ARQUIVO_INVALIDO");
    }

    @Test
    void ler_sem_sessao_e_nao_autenticado_qualquer_que_seja_o_corpo() {
        var resposta = http().post().uri("/api/v1/ambientes/1/importacoes/leituras")
                .retrieve().toBodilessEntity();

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tipo_fora_da_lista_e_corpo_invalido_e_tipo_ausente_e_validacao() {
        var sessao = novaSessao("semtipo");

        var desconhecido = ler(sessao, "BOLETO_DE_OUTRA_ADMINISTRADORA", pdfDoBoleto());
        assertThat(desconhecido.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(desconhecido.getBody()).containsEntry("codigo", "CORPO_INVALIDO");

        var ausente = ler(sessao, null, pdfDoBoleto());
        assertThat(ausente.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(ausente.getBody()).containsEntry("codigo", "VALIDACAO");
    }

    @Test
    void boleto_cuja_soma_nao_fecha_e_recusado_sem_itens() {
        var sessao = novaSessao("naofecha");
        byte[] pdf = PdfSintetico.comTexto(
                BoletoFicticio.padrao().comValorDoDocumento("579,00").linhas());

        var resposta = ler(sessao, NEON, pdf);

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(resposta.getBody())
                .containsEntry("codigo", "COMPOSICAO_NAO_CONFERE")
                .doesNotContainKey("itens");
    }

    private static byte[] pdfDoBoleto() {
        return PdfSintetico.comTexto(BoletoFicticio.padrao().linhas());
    }

    private static Map<String, Object> item(int linha, String descricao, int valor) {
        return Map.of("linha", linha, "descricao", descricao, "valor", valor);
    }

    private static Map<String, Object> itemDe(String documento, int linha, String descricao,
            int valor) {
        return Map.of("documento", documento, "linha", linha, "descricao", descricao,
                "valor", valor);
    }

    private ResponseEntity<Map<String, Object>> ler(Sessao sessao, String tipo, byte[] arquivo) {
        LinkedMultiValueMap<String, Object> corpo = new LinkedMultiValueMap<>();
        if (tipo != null) {
            corpo.add("tipo", tipo);
        }
        corpo.add("contaId", contaDaLeitura(sessao).toString());
        HttpHeaders cabecalhoDoArquivo = new HttpHeaders();
        cabecalhoDoArquivo.setContentType(MediaType.APPLICATION_PDF);
        corpo.add("arquivo", new HttpEntity<>(new ByteArrayResource(arquivo) {
            @Override
            public String getFilename() {
                return "boleto.pdf";
            }
        }, cabecalhoDoArquivo));

        return troca(http().post().uri(caminho(sessao, "/importacoes/leituras"))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo), sessao);
    }

    private ResponseEntity<Map<String, Object>> salvar(Sessao sessao, Integer meioId,
            Integer categoriaId, List<Map<String, Object>> itens) {
        Map<String, Object> corpo = Map.of("tipo", NEON, "meioId", meioId,
                "itens", itens.stream().map(item -> {
                    Map<String, Object> classificado = new HashMap<>(item);
                    classificado.putIfAbsent("documento", DOCUMENTO);
                    classificado.put("categoriaId", categoriaId);
                    return classificado;
                }).toList());
        return troca(http().post().uri(caminho(sessao, "/importacoes/lancamentos")).body(corpo),
                sessao);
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
                .findFirst().orElseGet(() -> criarConta(sessao, "Da leitura", List.of("BOLETO")));
    }

    private record Sessao(Integer ambienteId, String cookie) {
    }

    private Integer criarConta(Sessao sessao, String nome, List<String> meios) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", nome, "tipo", "CORRENTE",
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
