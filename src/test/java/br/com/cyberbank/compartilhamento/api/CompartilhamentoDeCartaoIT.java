package br.com.cyberbank.compartilhamento.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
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
class CompartilhamentoDeCartaoIT {

    @Container
    static final PostgreSQLContainer POSTGRES = BancoDeTeste.novoContainer();

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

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

    private record Sessao(Integer usuarioId, Integer ambienteId, String cookie, String email) {

        Sessao em(Integer outroAmbiente) {
            return new Sessao(usuarioId, outroAmbiente, cookie, email);
        }
    }

    private record Contrato(Integer contaId, Integer fisico, Integer virtual) {
    }

    @Test
    @SuppressWarnings("unchecked")
    void o_cartao_vai_direto_para_outro_ambiente_meu_e_so_ele_atravessa() {
        Sessao clt = novaSessao("direto");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");

        assertThat(compartilhar(clt, uv.virtual(), pj.ambienteId()).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(itens(get(pj, "/meios-de-pagamento")))
                .extracting(m -> m.get("id"))
                .as("o físico do contrato não existe para o PJ")
                .containsExactly(uv.virtual());

        var contrato = conta(pj, uv.contaId());
        var compartilhadaDe = mapa(contrato.get("compartilhadaDe"));
        assertThat(compartilhadaDe).containsEntry("ambienteId", clt.ambienteId());
        assertThat((List<Object>) compartilhadaDe.get("cartoes"))
                .as("é um cartão emprestado, não a conta inteira")
                .containsExactly(uv.virtual());

        assertThat(itens(get(clt, "/meios-de-pagamento/" + uv.virtual() + "/compartilhamentos")))
                .extracting(c -> c.get("ambienteDestinoId"))
                .containsExactly(pj.ambienteId());
    }

    @Test
    void o_destino_compra_com_o_cartao_e_cada_um_ve_o_que_lhe_cabe_da_fatura() {
        Sessao clt = novaSessao("fatura");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());
        Integer gasolina = criarCategoria(pj, "Gasolina");
        Integer mercado = criarCategoria(clt, "Mercado");

        assertThat(comprar(pj, uv.virtual(), gasolina, 30000, "Posto").getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        comprar(clt, uv.virtual(), mercado, 10000, "Feira");
        comprar(clt, uv.fisico(), mercado, 50000, "Atacado");

        var noPj = get(pj, "/faturas?contaId=" + uv.contaId()).getBody();
        var cartaoNoPj = mapa(noPj.get("cartao"));
        assertThat(cartaoNoPj).containsEntry("emprestado", true);
        assertThat(cartaoNoPj)
                .as("o limite é do contrato: a dívida conta os cartões que o PJ não vê")
                .containsEntry("dividaCentavos", 90000);
        assertThat(cartaoNoPj).containsEntry("suaParteCentavos", 30000);
        var abertaNoPj = itens(get(pj, "/faturas?contaId=" + uv.contaId())).get(0);
        assertThat(abertaNoPj).containsEntry("totalCentavos", 90000);

        Integer aberta = (Integer) abertaNoPj.get("id");
        var linhasNoPj = get(pj, "/faturas/" + aberta + "/lancamentos").getBody();
        var grupos = lista(linhasNoPj.get("cartoes"));
        assertThat(grupos).singleElement()
                .satisfies(grupo -> assertThat(grupo).containsEntry("meioId", uv.virtual()));
        var itensNoPj = lista(grupos.get(0).get("itens"));
        assertThat(itensNoPj).extracting(l -> l.get("descricao"))
                .as("a fatura inteira daquele cartão, e nada do físico")
                .containsExactlyInAnyOrder("Posto", "Feira");
        var feira = linha(itensNoPj, "Feira");
        assertThat(feira).containsEntry("deOutroAmbiente", true);
        assertThat(feira).containsEntry("ambienteNome", "Ambiente Pessoal");
        assertThat(feira).doesNotContainKey("categoria");
        assertThat(linha(itensNoPj, "Posto")).containsEntry("categoria", "Gasolina");

        var linhasNaOrigem = get(clt, "/faturas/" + aberta + "/lancamentos").getBody();
        assertThat(linhasNaOrigem).containsEntry("totalCentavos", 90000);
        var posto = linha(lista(lista(linhasNaOrigem.get("cartoes")).stream()
                .filter(g -> uv.virtual().equals(g.get("meioId"))).findFirst().orElseThrow()
                .get("itens")), "Posto");
        assertThat(posto).containsEntry("ambienteNome", "PJ");
        assertThat(posto).doesNotContainKey("categoria");
        assertThat(lista(linhasNaOrigem.get("partes")))
                .extracting(p -> p.get("ambienteNome"), p -> p.get("totalCentavos"))
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Ambiente Pessoal", 60000),
                        org.assertj.core.groups.Tuple.tuple("PJ", 30000));
    }

    @Test
    void no_patrimonio_do_destino_entra_so_a_parte_dele() {
        Sessao clt = novaSessao("patrimonio");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());

        comprar(pj, uv.virtual(), null, 30000, "Posto");
        comprar(clt, uv.fisico(), null, 50000, "Atacado");

        assertThat(patrimonio(pj)).isEqualTo(-30000);
        assertThat(conta(pj, uv.contaId())).containsEntry("saldoRealizadoCentavos", -30000);
        assertThat(patrimonio(clt))
                .as("na origem o contrato é dela, com a dívida inteira")
                .isEqualTo(-80000);
    }

    @Test
    void o_pagamento_do_destino_quita_a_fatura_e_liquida_tambem_o_que_a_origem_comprou() {
        Sessao clt = novaSessao("pagar");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());
        Integer c6 = criarConta(pj, "C6", 500000L);

        comprar(pj, uv.virtual(), null, 30000, "Posto");
        comprar(clt, uv.fisico(), null, 50000, "Atacado");

        Integer aberta = (Integer) itens(get(clt, "/faturas?contaId=" + uv.contaId())).get(0)
                .get("id");
        assertThat(post(clt, "/faturas/" + aberta + "/fechamento", Map.of()).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(post(pj, "/faturas/" + aberta + "/fechamento", Map.of()).getStatusCode())
                .as("fechar e abrir à mão é da origem")
                .isEqualTo(HttpStatus.NOT_FOUND);

        var paga = post(pj, "/faturas/" + aberta + "/pagamentos",
                Map.of("contaPagadoraId", c6, "valor", 80000));
        assertThat(paga.getStatusCode()).isEqualTo(HttpStatus.OK);

        var fechada = itens(get(clt, "/faturas?contaId=" + uv.contaId())).stream()
                .filter(f -> aberta.equals(f.get("id"))).findFirst().orElseThrow();
        assertThat(fechada).containsEntry("aPagarCentavos", 0);
        assertThat(fechada).containsEntry("encerrada", true);

        var linhas = get(clt, "/faturas/" + aberta + "/lancamentos").getBody();
        assertThat(lista(linhas.get("cartoes")).stream()
                .flatMap(g -> lista(g.get("itens")).stream())
                .map(l -> l.get("situacao")))
                .as("o PJ quitou, e a compra que a origem fez no físico liquidou junto")
                .containsOnly("REALIZADO")
                .hasSize(2);

        assertThat(patrimonio(pj))
                .as("o PJ pagou mais que a parte dele: o que sobra é crédito no contrato")
                .isEqualTo(500000 - 80000 + 50000);
    }

    @Test
    void o_destino_parcela_no_cartao_emprestado_e_as_faturas_futuras_nascem_no_contrato() {
        Sessao clt = novaSessao("parcelar");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());

        var parcelado = post(pj, "/parcelamentos", Map.of("meioId", uv.virtual(),
                "valor", 30000, "parcelas", 3, "dataEvento", hoje().toString(),
                "descricao", "Pneus"));
        assertThat(parcelado.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(itens(get(clt, "/faturas?contaId=" + uv.contaId())))
                .as("as três faturas são do contrato, que é da origem")
                .hasSize(3);
        assertThat(conta(pj, uv.contaId())).containsEntry("saldoRealizadoCentavos", -30000);
    }

    @Test
    void a_oferta_vai_pelo_email_e_quem_recebe_escolhe_o_ambiente() {
        Sessao abner = novaSessao("oferta-abner");
        Sessao bia = novaSessao("oferta-bia");
        Sessao casaDaBia = bia.em(novoAmbiente(bia, "Casa"));
        Contrato uv = criarCartao(abner, "UltraVioleta");

        var oferta = oferecer(abner, uv.virtual(), "OFERTA-BIA@exemplo.com");
        assertThat(oferta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Integer ofertaId = (Integer) oferta.getBody().get("id");

        assertThat(itens(get(abner, "/meios-de-pagamento/" + uv.virtual() + "/ofertas")))
                .extracting(o -> o.get("email"))
                .containsExactly("oferta-bia@exemplo.com");
        assertThat(itens(get(casaDaBia, "/meios-de-pagamento")))
                .as("antes do aceite a oferta não é uso")
                .isEmpty();

        var recebidas = itens(troca(http().get().uri("/api/v1/ofertas-de-cartao"), bia));
        assertThat(recebidas).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("cartao", "UltraVioleta · FREELANCE ****0987");
            assertThat(r).containsEntry("ambienteOrigemNome", "Ambiente Pessoal");
            assertThat(r).containsEntry("oferecidaPor", "oferta-abner");
        });

        assertThat(aceitar(bia, ofertaId, casaDaBia.ambienteId()).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        assertThat(itens(get(casaDaBia, "/meios-de-pagamento")))
                .extracting(m -> m.get("id"))
                .containsExactly(uv.virtual());
        assertThat(itens(get(bia, "/meios-de-pagamento")))
                .as("o cartão foi para a Casa, que ela escolheu, e não para o Pessoal dela")
                .isEmpty();
        assertThat(mapa(conta(casaDaBia, uv.contaId()).get("compartilhadaDe")))
                .as("quem empresta é o Abner, mesmo tendo sido a Bia a trazer")
                .containsEntry("emprestadaPorId", abner.usuarioId())
                .containsEntry("emprestadaPor", "oferta-abner");

        assertThat(itens(get(abner, "/meios-de-pagamento/" + uv.virtual() + "/compartilhamentos")))
                .singleElement().satisfies(c -> {
                    assertThat(c).containsEntry("ambienteDestinoNome", "Casa");
                    assertThat(c).containsEntry("recebidoPor", "oferta-bia");
                });
        assertThat(itens(get(abner, "/meios-de-pagamento/" + uv.virtual() + "/ofertas")))
                .as("aceita, a oferta sai da lista de pendentes")
                .isEmpty();

        assertThat(comprar(casaDaBia, uv.virtual(), null, 12000, "Farmácia").getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void as_recusas_da_oferta() {
        Sessao abner = novaSessao("recusas-abner");
        Sessao bia = novaSessao("recusas-bia");
        Sessao intrusa = novaSessao("recusas-intrusa");
        Contrato uv = criarCartao(abner, "UltraVioleta");
        Integer nubank = criarConta(abner, "Nubank", null);
        Integer pix = meioDa(abner, nubank);

        assertThat(oferecer(abner, pix, bia.email()).getBody())
                .containsEntry("codigo", "SO_CARTAO_SE_COMPARTILHA");
        assertThat(oferecer(abner, uv.virtual(), abner.email()).getBody())
                .containsEntry("codigo", "OFERTA_PARA_SI_MESMO");

        Integer ofertaId = (Integer) oferecer(abner, uv.virtual(), bia.email()).getBody()
                .get("id");
        assertThat(oferecer(abner, uv.virtual(), bia.email()).getBody())
                .containsEntry("codigo", "OFERTA_JA_PENDENTE");

        assertThat(aceitar(intrusa, ofertaId, intrusa.ambienteId()).getStatusCode())
                .as("oferta de outro e-mail não existe para quem não a recebeu")
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(aceitar(bia, ofertaId, abner.ambienteId()).getBody())
                .as("só um ambiente em que ela altera o dado")
                .containsEntry("codigo", "AMBIENTE_DESTINO_INVALIDO");

        assertThat(troca(http().post().uri("/api/v1/ofertas-de-cartao/" + ofertaId + "/recusa"),
                bia).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(aceitar(bia, ofertaId, bia.ambienteId()).getBody())
                .containsEntry("codigo", "OFERTA_NAO_PENDENTE");

        Integer outra = (Integer) oferecer(abner, uv.virtual(), bia.email()).getBody().get("id");
        assertThat(troca(http().delete().uri(caminho(abner, "/meios-de-pagamento/"
                + uv.virtual() + "/ofertas/" + outra)), abner).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(itens(troca(http().get().uri("/api/v1/ofertas-de-cartao"), bia)))
                .as("cancelada, a oferta some para quem ia receber")
                .isEmpty();
    }

    @Test
    void quem_trouxe_o_cartao_e_sai_do_ambiente_leva_o_cartao_junto() {
        Sessao abner = novaSessao("leva-abner");
        Sessao casa = abner.em(novoAmbiente(abner, "Casa"));
        Sessao bia = novaSessao("leva-bia");
        Sessao carlos = novaSessao("leva-carlos");
        convidarEAceitar(casa, bia.email(), "EDITOR", bia);
        Contrato doCarlos = criarCartao(carlos, "Roxinho");

        Integer ofertaId = (Integer) oferecer(carlos, doCarlos.virtual(), bia.email()).getBody()
                .get("id");
        assertThat(aceitar(bia, ofertaId, casa.ambienteId()).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(itens(get(casa, "/meios-de-pagamento")))
                .extracting(m -> m.get("id"))
                .as("o Abner, dono da Casa, usa o cartão que a Bia trouxe")
                .containsExactly(doCarlos.virtual());

        Sessao biaNaCasa = bia.em(casa.ambienteId());
        assertThat(troca(http().delete().uri(caminho(biaNaCasa, "/membros/" + bia.usuarioId())),
                biaNaCasa).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(itens(get(casa, "/meios-de-pagamento"))).isEmpty();
        assertThat(itens(get(carlos, "/meios-de-pagamento/" + doCarlos.virtual()
                + "/compartilhamentos"))).isEmpty();
    }

    @Test
    void a_origem_revoga_e_o_dono_do_destino_devolve() {
        Sessao clt = novaSessao("revogar");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Sessao casa = clt.em(novoAmbiente(clt, "Casa"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());
        compartilhar(clt, uv.virtual(), casa.ambienteId());
        comprar(pj, uv.virtual(), null, 30000, "Posto");

        assertThat(troca(http().delete().uri(caminho(clt, "/meios-de-pagamento/"
                + uv.virtual() + "/compartilhamentos/" + pj.ambienteId())), clt)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(troca(http().delete().uri(caminho(casa, "/meios-de-pagamento/"
                + uv.virtual() + "/compartilhamentos/" + casa.ambienteId())), casa)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(itens(get(pj, "/meios-de-pagamento"))).isEmpty();
        assertThat(itens(get(casa, "/meios-de-pagamento"))).isEmpty();
        assertThat(itens(get(pj, "/lancamentos")))
                .extracting(l -> l.get("descricao"))
                .as("revogar não apaga o que o PJ lançou")
                .containsExactly("Posto");
        assertThat(itens(get(clt, "/faturas?contaId=" + uv.contaId())).get(0))
                .containsEntry("totalCentavos", 30000);
    }

    @Test
    void no_banco_o_destino_nao_le_o_outro_cartao_nem_liquida_fatura_que_nao_encerrou()
            throws SQLException {
        Sessao clt = novaSessao("rls");
        Sessao pj = clt.em(novoAmbiente(clt, "PJ"));
        Contrato uv = criarCartao(clt, "UltraVioleta");
        compartilhar(clt, uv.virtual(), pj.ambienteId());
        Integer atacado = (Integer) comprar(clt, uv.fisico(), null, 50000, "Atacado").getBody()
                .get("id");
        Integer aberta = (Integer) itens(get(clt, "/faturas?contaId=" + uv.contaId())).get(0)
                .get("id");

        try (Connection conexao = BancoDeTeste.conexaoDaAplicacao(POSTGRES)) {
            conexao.setAutoCommit(false);
            comoAmbiente(conexao, pj);

            assertThat(contar(conexao, "SELECT count(*) FROM lancamento WHERE id = " + atacado))
                    .as("o agregado atravessa, a linha do outro cartão não")
                    .isZero();
            assertThat(contar(conexao, "SELECT count(*) FROM meio WHERE id = " + uv.fisico()))
                    .isZero();
            assertThat(contar(conexao, "SELECT total_centavos FROM totais_das_faturas(ARRAY["
                    + aberta + "]::bigint[])")).isEqualTo(50000);
            assertThat(contar(conexao,
                    "SELECT liquidar_provisionados_da_fatura(" + aberta + ")"))
                    .as("fatura aberta não encerrou, e a função não liquida")
                    .isZero();
            assertThat(executar(conexao, "UPDATE conta SET nome = 'x' WHERE id = "
                    + uv.contaId())).as("ver o contrato não é poder alterá-lo").isZero();
            conexao.rollback();

            Sessao estranho = novaSessao("rls-estranho");
            comoAmbiente(conexao, estranho);
            assertThat(contar(conexao, "SELECT count(*) FROM totais_das_faturas(ARRAY["
                    + aberta + "]::bigint[])"))
                    .as("quem não tem o cartão não recebe nem o agregado")
                    .isZero();
            assertThat(contar(conexao, "SELECT saldo_do_contrato_de_cartao(" + uv.contaId()
                    + ", current_date + 1)")).isZero();
            conexao.rollback();
        }
    }

    private Contrato criarCartao(Sessao sessao, String nome) {
        var resposta = post(sessao, "/contas", new HashMap<>(Map.of(
                "nome", nome, "tipo", "CARTAO", "diaVencimento", 5, "diasAntesFechamento", 8,
                "limite", 1000000,
                "cartoes", List.of("FÍSICO ****1234", "FREELANCE ****0987"))));
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Integer contaId = (Integer) resposta.getBody().get("id");

        Map<String, Integer> porNome = new HashMap<>();
        for (var meio : itens(get(sessao, "/meios-de-pagamento"))) {
            if (contaId.equals(meio.get("contaId"))) {
                porNome.put((String) meio.get("nome"), (Integer) meio.get("id"));
            }
        }
        return new Contrato(contaId, porNome.get("FÍSICO ****1234"),
                porNome.get("FREELANCE ****0987"));
    }

    private Integer criarConta(Sessao sessao, String nome, Long saldoInicial) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", nome, "tipo", "CORRENTE",
                "meios", List.of("PIX")));
        corpo.put("saldoInicial", saldoInicial);
        var resposta = post(sessao, "/contas", corpo);
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private Integer meioDa(Sessao sessao, Integer contaId) {
        return (Integer) itens(get(sessao, "/meios-de-pagamento")).stream()
                .filter(m -> contaId.equals(m.get("contaId")))
                .findFirst().orElseThrow().get("id");
    }

    private Integer criarCategoria(Sessao sessao, String nome) {
        var resposta = post(sessao, "/categorias",
                Map.of("nome", nome, "sentido", "SAIDA", "cor", "OCRE"));
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) resposta.getBody().get("id");
    }

    private ResponseEntity<Map<String, Object>> comprar(Sessao sessao, Integer meioId,
            Integer categoriaId, int valor, String descricao) {
        Map<String, Object> corpo = new HashMap<>(Map.of("meioId", meioId, "sentido", "SAIDA",
                "valor", valor, "dataEvento", hoje().toString(), "descricao", descricao));
        if (categoriaId != null) {
            corpo.put("categoriaId", categoriaId);
        }
        return post(sessao, "/lancamentos", corpo);
    }

    private ResponseEntity<Map<String, Object>> compartilhar(Sessao origem, Integer meioId,
            Integer destinoId) {
        return post(origem, "/meios-de-pagamento/" + meioId + "/compartilhamentos",
                Map.of("ambienteDestinoId", destinoId));
    }

    private ResponseEntity<Map<String, Object>> oferecer(Sessao origem, Integer meioId,
            String email) {
        return post(origem, "/meios-de-pagamento/" + meioId + "/ofertas", Map.of("email", email));
    }

    private ResponseEntity<Map<String, Object>> aceitar(Sessao quem, Integer ofertaId,
            Integer ambienteDestinoId) {
        return troca(http().post().uri("/api/v1/ofertas-de-cartao/" + ofertaId + "/aceite")
                .body(Map.of("ambienteDestinoId", ambienteDestinoId)), quem);
    }

    private void convidarEAceitar(Sessao dono, String email, String papel, Sessao convidado) {
        var convite = post(dono, "/convites", Map.of("email", email, "papel", papel));
        assertThat(convite.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(troca(http().post().uri("/api/v1/convites/" + convite.getBody().get("id")
                + "/aceite"), convidado).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private Integer novoAmbiente(Sessao sessao, String nome) {
        var criado = troca(http().post().uri("/api/v1/ambientes").body(Map.of("nome", nome)),
                sessao);
        assertThat(criado.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (Integer) criado.getBody().get("id");
    }

    private Map<String, Object> conta(Sessao sessao, Integer contaId) {
        return itens(get(sessao, "/contas")).stream()
                .filter(c -> contaId.equals(c.get("id")))
                .findFirst().orElseThrow();
    }

    private long patrimonio(Sessao sessao) {
        return ((Number) get(sessao, "/contas").getBody().get("patrimonioCentavos")).longValue();
    }

    private static LocalDate hoje() {
        return LocalDate.now(BRASILIA);
    }

    private static Map<String, Object> linha(List<Map<String, Object>> linhas, String descricao) {
        return linhas.stream().filter(l -> descricao.equals(l.get("descricao")))
                .findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return (Map<String, Object>) valor;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> lista(Object valor) {
        return (List<Map<String, Object>>) valor;
    }

    private ResponseEntity<Map<String, Object>> get(Sessao sessao, String sufixo) {
        return troca(http().get().uri(caminho(sessao, sufixo)), sessao);
    }

    private ResponseEntity<Map<String, Object>> post(Sessao sessao, String sufixo,
            Map<String, Object> corpo) {
        return troca(http().post().uri(caminho(sessao, sufixo)).body(corpo), sessao);
    }

    private String caminho(Sessao sessao, String sufixo) {
        return "/api/v1/ambientes/" + sessao.ambienteId() + sufixo;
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

        var perfil = (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) http().get()
                .uri("/api/v1/usuarios/atual")
                .header(HttpHeaders.COOKIE, cookie)
                .retrieve().toEntity(Map.class);

        return new Sessao((Integer) perfil.getBody().get("id"),
                (Integer) itens(ambientes).get(0).get("id"), cookie, email);
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> troca(RestClient.RequestHeadersSpec<?> spec,
            Sessao sessao) {
        if (sessao.cookie() != null) {
            spec = spec.header(HttpHeaders.COOKIE, sessao.cookie());
        }
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) spec.retrieve()
                .toEntity(Map.class);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> itens(ResponseEntity<Map<String, Object>> resposta) {
        return (List<Map<String, Object>>) resposta.getBody().get("itens");
    }

    private static void comoAmbiente(Connection conexao, Sessao sessao) throws SQLException {
        executar(conexao, "SELECT set_config('app.usuario_id', '" + sessao.usuarioId()
                + "', true), set_config('app.ambiente_id', '" + sessao.ambienteId()
                + "', true)");
    }

    private static int executar(Connection conexao, String sql) throws SQLException {
        try (PreparedStatement comando = conexao.prepareStatement(sql)) {
            if (comando.execute()) {
                return 0;
            }
            return comando.getUpdateCount();
        }
    }

    private static int contar(Connection conexao, String sql) throws SQLException {
        try (PreparedStatement comando = conexao.prepareStatement(sql);
                var resultado = comando.executeQuery()) {
            if (!resultado.next()) {
                return 0;
            }
            return resultado.getInt(1);
        }
    }

    private RestClient http() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + porta)
                .defaultStatusHandler(status -> true, (requisicao, resposta) -> { })
                .build();
    }
}
