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
class FaturaOfxIT {

    private static final DateTimeFormatter OFX = DateTimeFormatter.ofPattern("uuuuMMdd");
    private static final CicloDaFatura CICLO = new CicloDaFatura(18, 7);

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

    private static YearMonth aberta() {
        return CICLO.competenciaCorrenteEm(LocalDate.now(ZoneId.of("America/Sao_Paulo")));
    }

    private static String dia(LocalDate data) {
        return data.format(OFX);
    }

    private static byte[] ofxDaAberta() {
        LocalDate fechamento = CICLO.fechamentoDe(aberta());
        LocalDate inicio = CICLO.fechamentoDe(aberta().minusMonths(1));
        LocalDate compra = inicio.plusDays(1);
        return OfxFicticio.vazio()
                .periodo(dia(inicio), dia(fechamento))
                .com("DEBIT", dia(compra), "-50.00", "a1", "Padaria Central")
                .com("DEBIT", dia(compra), "-1.75", "a1", "IOF de Loja X")
                .com("CREDIT", dia(compra), "300.00", "b2", "Pagamento recebido")
                .com("DEBIT", dia(inicio), "-200.00", "c3", "Loja Y - Parcela 2/5")
                .saldo("-251.75")
                .bytes(StandardCharsets.UTF_8);
    }

    private static byte[] ofxDaAbertaComUmaLinhaNova() {
        LocalDate fechamento = CICLO.fechamentoDe(aberta());
        LocalDate inicio = CICLO.fechamentoDe(aberta().minusMonths(1));
        LocalDate compra = inicio.plusDays(1);
        return OfxFicticio.vazio()
                .periodo(dia(inicio), dia(fechamento))
                .com("DEBIT", dia(compra.plusDays(1)), "-30.00", "z9", "Farmacia")
                .com("DEBIT", dia(compra), "-50.00", "a1", "Padaria Central")
                .com("DEBIT", dia(compra), "-1.75", "a1", "IOF de Loja X")
                .com("CREDIT", dia(compra), "300.00", "b2", "Pagamento recebido")
                .com("DEBIT", dia(inicio), "-200.00", "c3", "Loja Y - Parcela 2/5")
                .saldo("-281.75")
                .bytes(StandardCharsets.UTF_8);
    }

    private static byte[] ofxDaAnterior() {
        YearMonth anterior = aberta().minusMonths(1);
        LocalDate fechamento = CICLO.fechamentoDe(anterior);
        LocalDate inicio = CICLO.fechamentoDe(anterior.minusMonths(1));
        return OfxFicticio.vazio()
                .periodo(dia(inicio), dia(fechamento))
                .com("DEBIT", dia(inicio.plusDays(2)), "-100.00", "d4", "Mercado")
                .com("DEBIT", dia(inicio), "-200.00", "c3", "Loja Y - Parcela 1/5")
                .saldo("-300.00")
                .bytes(StandardCharsets.UTF_8);
    }

    @Test
    @SuppressWarnings("unchecked")
    void a_fatura_aberta_casa_com_o_manual_cria_o_parcelamento_e_a_anterior_nasce_paga() {
        var sessao = novaSessao("ofx");
        Integer corrente = criarCorrente(sessao);
        Integer cartao = criarCartao(sessao, corrente);
        Integer meio = meioDe(sessao, cartao);
        Integer compras = criarCategoria(sessao, "Compras", "SAIDA");
        LocalDate diaDaCompra = CICLO.fechamentoDe(aberta().minusMonths(1)).plusDays(1);
        Integer manual = lancarAMao(sessao, meio, compras, 5000, diaDaCompra);

        var leitura = ler(sessao, cartao, ofxDaAberta(), null).getBody();

        assertThat((Map<String, Object>) leitura.get("conferencia"))
                .containsEntry("situacao", "CONFERIDA").containsEntry("por", "ARQUIVO")
                .containsEntry("total", 25175);
        assertThat(leitura).containsEntry("faturaSugerida", aberta().toString());
        assertThat((List<Map<String, Object>>) leitura.get("pagamentos")).hasSize(1);
        var itens = (List<Map<String, Object>>) leitura.get("itens");
        assertThat(itens).extracting(i -> i.get("descricao"), i -> i.get("estado"),
                        i -> i.get("lancamentoId"))
                .containsExactly(
                        tuple("Padaria Central", "LANCADO_A_MAO", manual),
                        tuple("IOF de Loja X", "NOVO", null),
                        tuple("Loja Y - Parcela 2/5", "PARCELA_NOVA", null));

        var lancado = lancar(sessao, cartao, meio, aberta(), compras, null, List.of(
                itemDe(itens.get(0), manual), itemDe(itens.get(1), null),
                itemDe(itens.get(2), null)));
        assertThat(lancado.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var lancados = (List<Map<String, Object>>) lancado.getBody().get("itens");
        assertThat(lancados).extracting(i -> i.get("casado")).containsExactly(true, false, false);

        var parcela = detalhe(sessao, lancados.get(2).get("lancamentoId"));
        assertThat((Map<String, Object>) parcela.get("serie"))
                .containsEntry("numero", 2).containsEntry("parcelas", 5);

        var releitura = (List<Map<String, Object>>) ler(sessao, cartao, ofxDaAberta(), null)
                .getBody().get("itens");
        assertThat(releitura).extracting(i -> i.get("estado")).containsOnly("JA_IMPORTADO");

        var andamento = (List<Map<String, Object>>) ler(sessao, cartao, ofxDaAbertaComUmaLinhaNova(),
                null).getBody().get("itens");
        assertThat(andamento).extracting(i -> i.get("descricao"), i -> i.get("estado"))
                .containsExactly(
                        tuple("Farmacia", "NOVO"),
                        tuple("Padaria Central", "JA_IMPORTADO"),
                        tuple("IOF de Loja X", "JA_IMPORTADO"),
                        tuple("Loja Y - Parcela 2/5", "JA_IMPORTADO"));

        var anterior = ler(sessao, cartao, ofxDaAnterior(), null).getBody();
        YearMonth competenciaAnterior = aberta().minusMonths(1);
        assertThat(anterior).containsEntry("faturaSugerida", competenciaAnterior.toString());
        var itensDaAnterior = (List<Map<String, Object>>) anterior.get("itens");
        assertThat(itensDaAnterior).extracting(i -> i.get("estado"))
                .containsExactly("NOVO", "PARCELA_ANTERIOR");
        assertThat(itensDaAnterior.get(1)).containsEntry("categoriaDoParcelamento", compras);
        assertThat(itensDaAnterior.get(0)).containsEntry("categoriaDoParcelamento", null);

        var criada = lancar(sessao, cartao, meio, competenciaAnterior, compras,
                Map.of("contaId", corrente, "data", CICLO.vencimentoDe(competenciaAnterior).toString()),
                List.of(itemDe(itensDaAnterior.get(0), null), itemDe(itensDaAnterior.get(1), null)));
        assertThat(criada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(criada.getBody()).containsEntry("faturaCriada", true);
        assertThat((Map<String, Object>) criada.getBody().get("pagamento"))
                .containsEntry("valorCentavos", 30000).containsEntry("complementar", false);

        var primeira = detalhe(sessao, ((List<Map<String, Object>>) criada.getBody().get("itens"))
                .get(1).get("lancamentoId"));
        assertThat((Map<String, Object>) primeira.get("serie")).containsEntry("numero", 1);
        assertThat(((Map<String, Object>) parcela.get("serie")).get("parcelamentoId"))
                .isEqualTo(((Map<String, Object>) primeira.get("serie")).get("parcelamentoId"));

        var faturaAnterior = faturas(sessao, cartao).stream()
                .filter(f -> competenciaAnterior.toString().equals(f.get("competencia")))
                .findFirst().orElseThrow();
        var linhasDaAnterior = (List<Map<String, Object>>) ((List<Map<String, Object>>) troca(
                http().get().uri(caminho(sessao, "/faturas/" + faturaAnterior.get("id") + "/lancamentos")),
                sessao).getBody().get("cartoes")).get(0).get("itens");
        assertThat(linhasDaAnterior).filteredOn(l -> l.get("parcela") != null)
                .singleElement().satisfies(l -> assertThat(l)
                        .containsEntry("parcela", 1).containsEntry("parcelas", 5));
        assertThat(faturaAnterior).containsEntry("status", "FECHADA")
                .containsEntry("totalCentavos", 30000).containsEntry("aPagarCentavos", 0)
                .containsEntry("encerrada", true);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sem_saldo_no_arquivo_a_leitura_pede_o_total_e_com_ele_confere() {
        var sessao = novaSessao("total");
        Integer cartao = criarCartao(sessao, criarCorrente(sessao));
        LocalDate inicio = CICLO.fechamentoDe(aberta().minusMonths(1));
        byte[] arquivo = OfxFicticio.vazio()
                .com("DEBIT", dia(inicio.plusDays(1)), "-10.00", "x", "Banca")
                .saldo(null).bytes(StandardCharsets.UTF_8);

        var semTotal = ler(sessao, cartao, arquivo, null).getBody();
        assertThat((Map<String, Object>) semTotal.get("conferencia"))
                .containsEntry("situacao", "TOTAL_NECESSARIO").containsEntry("somaLida", 1000);
        assertThat((List<?>) semTotal.get("itens")).isEmpty();

        var errado = ler(sessao, cartao, arquivo, 999L).getBody();
        assertThat((Map<String, Object>) errado.get("conferencia"))
                .containsEntry("situacao", "NAO_CONFERE");

        var certo = ler(sessao, cartao, arquivo, 1000L).getBody();
        assertThat((Map<String, Object>) certo.get("conferencia"))
                .containsEntry("situacao", "CONFERIDA").containsEntry("por", "USUARIO");
        assertThat((List<?>) certo.get("itens")).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void a_mesma_linha_nao_entra_duas_vezes_e_fatura_fora_da_janela_e_recusada() {
        var sessao = novaSessao("repetida");
        Integer corrente = criarCorrente(sessao);
        Integer cartao = criarCartao(sessao, corrente);
        Integer meio = meioDe(sessao, cartao);
        Integer compras = criarCategoria(sessao, "Compras", "SAIDA");
        var itens = (List<Map<String, Object>>) ler(sessao, cartao, ofxDaAberta(), null)
                .getBody().get("itens");
        List<Map<String, Object>> lote = List.of(itemDe(itens.get(1), null));

        assertThat(lancar(sessao, cartao, meio, aberta(), compras, null, lote).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        var repetida = lancar(sessao, cartao, meio, aberta(), compras, null, lote);
        assertThat(repetida.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(repetida.getBody()).containsEntry("codigo", "LINHA_JA_LANCADA");

        var longe = lancar(sessao, cartao, meio, aberta().minusMonths(3), compras,
                Map.of("contaId", corrente, "data", "2020-01-01"),
                List.of(itemDe(itens.get(0), null)));
        assertThat(longe.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(longe.getBody()).containsEntry("codigo", "FATURA_NAO_IMPORTAVEL");
    }

    private static byte[] ofxDaAnteriorParaClassificar(boolean comFarmacia) {
        YearMonth anterior = aberta().minusMonths(1);
        LocalDate fechamento = CICLO.fechamentoDe(anterior);
        LocalDate inicio = CICLO.fechamentoDe(anterior.minusMonths(1));
        OfxFicticio arquivo = OfxFicticio.vazio().periodo(dia(inicio), dia(fechamento));
        if (comFarmacia) {
            arquivo = arquivo.com("DEBIT", dia(inicio.plusDays(4)), "-30.00", "f6", "Farmacia");
        }
        return arquivo
                .com("DEBIT", dia(inicio.plusDays(2)), "-100.00", "d4", "Mercado")
                .com("DEBIT", dia(inicio.plusDays(3)), "-10.00", "e5", "Banca")
                .com("DEBIT", dia(inicio.plusDays(3)), "-40.00", "g7", "Cobranca indevida")
                .saldo(comFarmacia ? "-180.00" : "-150.00")
                .bytes(StandardCharsets.UTF_8);
    }

    @Test
    @SuppressWarnings("unchecked")
    void classifica_no_rascunho_efetiva_tudo_de_uma_vez_e_a_releitura_paga_so_o_que_entrou() {
        var sessao = novaSessao("rascunho");
        Integer corrente = criarCorrente(sessao);
        Integer cartao = criarCartao(sessao, corrente);
        Integer meio = meioDe(sessao, cartao);
        Integer compras = criarCategoria(sessao, "Compras", "SAIDA");
        YearMonth competenciaAnterior = aberta().minusMonths(1);
        String vencimento = CICLO.vencimentoDe(competenciaAnterior).toString();

        var itens = (List<Map<String, Object>>) ler(sessao, cartao,
                ofxDaAnteriorParaClassificar(false), null).getBody().get("itens");
        assertThat(itens).extracting(i -> i.get("descricao"))
                .containsExactly("Mercado", "Banca", "Cobranca indevida");
        Object mercado = itens.get(0).get("chave");
        Object indevida = itens.get(2).get("chave");

        assertThat(rascunho(sessao, cartao, List.of(mercado), "CLASSIFICAR", compras)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rascunho(sessao, cartao, List.of(indevida), "IGNORAR", null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        var comRascunho = (List<Map<String, Object>>) ler(sessao, cartao,
                ofxDaAnteriorParaClassificar(false), null).getBody().get("itens");
        assertThat(comRascunho).extracting(i -> ((Map<String, Object>) i.get("rascunho")).get("categoriaId"),
                        i -> ((Map<String, Object>) i.get("rascunho")).get("ignorada"))
                .containsExactly(tuple(compras, false), tuple(null, false), tuple(null, true));
        assertThat(faturaSeExistir(sessao, cartao, competenciaAnterior)).isNull();

        Map<String, Object> comCategoria = new HashMap<>(itemDe(itens.get(0), null));
        comCategoria.put("categoriaId", compras);
        var efetivada = efetivar(sessao, cartao, meio, competenciaAnterior,
                Map.of("contaId", corrente, "data", vencimento),
                List.of(comCategoria, itemDe(itens.get(1), null)), List.of(indevida));
        assertThat(efetivada.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(efetivada.getBody()).containsEntry("faturaCriada", true);
        assertThat((Map<String, Object>) efetivada.getBody().get("pagamento"))
                .containsEntry("valorCentavos", 11000).containsEntry("complementar", false);

        var lancados = (List<Map<String, Object>>) efetivada.getBody().get("itens");
        assertThat(detalhe(sessao, lancados.get(0).get("lancamentoId"))).containsKey("categoria");
        assertThat(detalhe(sessao, lancados.get(1).get("lancamentoId")))
                .doesNotContainKey("categoria");
        assertThat(faturaDe(sessao, cartao, competenciaAnterior))
                .containsEntry("totalCentavos", 11000).containsEntry("aPagarCentavos", 0);

        var releitura = (List<Map<String, Object>>) ler(sessao, cartao,
                ofxDaAnteriorParaClassificar(false), null).getBody().get("itens");
        assertThat(releitura).extracting(i -> i.get("estado"))
                .containsExactly("JA_IMPORTADO", "JA_IMPORTADO", "IGNORADO");
        assertThat(releitura).extracting(i -> ((Map<String, Object>) i.get("rascunho")).get("ignorada"))
                .containsOnly(false);

        var comNova = (List<Map<String, Object>>) ler(sessao, cartao,
                ofxDaAnteriorParaClassificar(true), null).getBody().get("itens");
        assertThat(comNova).extracting(i -> i.get("descricao"), i -> i.get("estado"))
                .startsWith(tuple("Farmacia", "NOVO"));

        var complemento = efetivar(sessao, cartao, meio, competenciaAnterior, null,
                List.of(itemDe(comNova.get(0), null)), List.of());
        assertThat(complemento.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat((Map<String, Object>) complemento.getBody().get("pagamento"))
                .containsEntry("valorCentavos", 3000).containsEntry("complementar", true)
                .containsEntry("contaPagadoraId", corrente).containsEntry("dia", vencimento);
        assertThat(faturaDe(sessao, cartao, competenciaAnterior))
                .containsEntry("totalCentavos", 14000).containsEntry("aPagarCentavos", 0)
                .containsEntry("encerrada", true);

        var deNovo = efetivar(sessao, cartao, meio, competenciaAnterior, null, List.of(),
                List.of(indevida));
        assertThat(deNovo.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private ResponseEntity<Map<String, Object>> rascunho(Sessao sessao, Integer cartao,
            List<Object> chaves, String acao, Integer categoria) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("contaId", cartao);
        corpo.put("chaves", chaves);
        corpo.put("acao", acao);
        corpo.put("categoriaId", categoria);
        return troca(http().put().uri(caminho(sessao, "/importacoes/faturas-ofx/rascunho"))
                .body(corpo), sessao);
    }

    private Map<String, Object> faturaDe(Sessao sessao, Integer cartao, YearMonth competencia) {
        return faturas(sessao, cartao).stream()
                .filter(f -> competencia.toString().equals(f.get("competencia")))
                .findFirst().orElseThrow();
    }

    private Map<String, Object> faturaSeExistir(Sessao sessao, Integer cartao,
            YearMonth competencia) {
        return faturas(sessao, cartao).stream()
                .filter(f -> competencia.toString().equals(f.get("competencia")))
                .findFirst().orElse(null);
    }

    @Test
    void arquivo_que_nao_e_ofx_e_recusado() {
        var sessao = novaSessao("invalido");
        Integer cartao = criarCartao(sessao, criarCorrente(sessao));

        var resposta = ler(sessao, cartao, "%PDF-1.7".getBytes(StandardCharsets.US_ASCII), null);

        assertThat(resposta.getStatusCode().value()).isEqualTo(422);
        assertThat(resposta.getBody()).containsEntry("codigo", "OFX_INVALIDO");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> itemDe(Map<String, Object> lido, Integer casarCom) {
        Map<String, Object> item = new HashMap<>();
        item.put("chave", lido.get("chave"));
        item.put("data", lido.get("data"));
        item.put("descricao", lido.get("descricao"));
        item.put("valor", lido.get("valor"));
        item.put("casarCom", casarCom);
        Map<String, Object> parcela = (Map<String, Object>) lido.get("parcela");
        if (parcela != null) {
            item.put("parcela", Map.of("numero", parcela.get("numero"), "de", parcela.get("de"),
                    "compra", parcela.get("compra")));
        }
        return item;
    }

    private ResponseEntity<Map<String, Object>> ler(Sessao sessao, Integer cartao, byte[] bytes,
            Long total) {
        LinkedMultiValueMap<String, Object> corpo = new LinkedMultiValueMap<>();
        HttpHeaders cabecalho = new HttpHeaders();
        cabecalho.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        corpo.add("arquivo", new HttpEntity<>(new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "fatura.ofx";
            }
        }, cabecalho));
        corpo.add("contaId", String.valueOf(cartao));
        corpo.add("perfil", "NUBANK");
        if (total != null) {
            corpo.add("totalDaFatura", String.valueOf(total));
        }
        return troca(http().post().uri(caminho(sessao, "/importacoes/faturas-ofx/leituras"))
                .contentType(MediaType.MULTIPART_FORM_DATA).body(corpo), sessao);
    }

    private ResponseEntity<Map<String, Object>> lancar(Sessao sessao, Integer cartao,
            Integer meio, YearMonth competencia, Integer categoria, Map<String, Object> pagamento,
            List<Map<String, Object>> itens) {
        List<Map<String, Object>> classificados = new ArrayList<>();
        for (Map<String, Object> item : itens) {
            Map<String, Object> copia = new HashMap<>(item);
            if (copia.get("casarCom") == null) {
                copia.put("categoriaId", categoria);
            }
            classificados.add(copia);
        }
        return efetivar(sessao, cartao, meio, competencia, pagamento, classificados, List.of());
    }

    private ResponseEntity<Map<String, Object>> efetivar(Sessao sessao, Integer cartao,
            Integer meio, YearMonth competencia, Map<String, Object> pagamento,
            List<Map<String, Object>> itens, List<Object> ignorados) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("contaId", cartao);
        corpo.put("meioId", meio);
        corpo.put("competencia", competencia.toString());
        corpo.put("pagamento", pagamento);
        corpo.put("itens", new ArrayList<>(itens));
        corpo.put("ignorados", new ArrayList<>(ignorados));
        return troca(http().post().uri(caminho(sessao, "/importacoes/faturas-ofx/lancamentos"))
                .body(corpo), sessao);
    }

    private Map<String, Object> detalhe(Sessao sessao, Object lancamentoId) {
        return troca(http().get().uri(caminho(sessao, "/lancamentos/" + lancamentoId)), sessao)
                .getBody();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> faturas(Sessao sessao, Integer cartao) {
        return (List<Map<String, Object>>) troca(http().get()
                .uri(caminho(sessao, "/faturas?contaId=" + cartao)), sessao).getBody().get("itens");
    }

    private Integer lancarAMao(Sessao sessao, Integer meio, Integer categoria, long valor,
            LocalDate dia) {
        var resposta = troca(http().post().uri(caminho(sessao, "/lancamentos")).body(Map.of(
                "meioId", meio, "categoriaId", categoria, "sentido", "SAIDA", "valor", valor,
                "dataEvento", dia.toString(), "descricao", "Pão")), sessao);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private Integer criarCorrente(Sessao sessao) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", "Corrente", "tipo", "CORRENTE",
                "meios", List.of("TED")));
        corpo.put("saldoInicial", 100000L);
        var resposta = troca(http().post().uri(caminho(sessao, "/contas")).body(corpo), sessao);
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
    private Integer meioDe(Sessao sessao, Integer contaId) {
        var meios = (List<Map<String, Object>>) troca(
                http().get().uri(caminho(sessao, "/meios-de-pagamento")), sessao)
                .getBody().get("itens");
        return (Integer) meios.stream().filter(m -> contaId.equals(m.get("contaId")))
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
