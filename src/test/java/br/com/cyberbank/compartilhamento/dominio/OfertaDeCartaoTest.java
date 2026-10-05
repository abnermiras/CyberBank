package br.com.cyberbank.compartilhamento.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;

import org.junit.jupiter.api.Test;

class OfertaDeCartaoTest {

    private static final Instant AGORA = Instant.parse("2026-10-04T12:00:00Z");
    private static final Instant DEPOIS = Instant.parse("2026-10-05T09:00:00Z");

    private static OfertaDeCartao pendente() {
        return new OfertaDeCartao(5L, 12L, 1L, "UltraVioleta · FREELANCE", "bia@exemplo.com",
                SituacaoDaOferta.PENDENTE, 9L, AGORA, null);
    }

    private static void exigeCodigo(Runnable acao, CodigoDeErro codigo) {
        assertThatThrownBy(acao::run)
                .isInstanceOfSatisfying(RegraDeDominioException.class,
                        e -> assertThat(e.codigo()).isEqualTo(codigo));
    }

    @Test
    void o_dono_oferece_um_cartao_de_credito_a_um_email() {
        OfertaDeCartao nova = OfertaDeCartao.nova(12L, true, "UltraVioleta · FREELANCE", 1L, true,
                "bia@exemplo.com", "abner@exemplo.com", false, 9L, AGORA);

        assertThat(nova.situacao()).isEqualTo(SituacaoDaOferta.PENDENTE);
        assertThat(nova.email()).isEqualTo("bia@exemplo.com");
        assertThat(nova.oferecidaPor()).isEqualTo(9L);
        assertThat(nova.respondidaEm()).isNull();
    }

    @Test
    void so_quem_compartilha_oferece_e_so_cartao_de_credito() {
        exigeCodigo(() -> OfertaDeCartao.nova(12L, true, "c", 1L, false, "bia@exemplo.com",
                "abner@exemplo.com", false, 9L, AGORA), CodigoDeErro.SEM_PERMISSAO);
        exigeCodigo(() -> OfertaDeCartao.nova(12L, false, "c", 1L, true, "bia@exemplo.com",
                "abner@exemplo.com", false, 9L, AGORA), CodigoDeErro.SO_CARTAO_SE_COMPARTILHA);
    }

    @Test
    void oferecer_a_si_mesmo_e_recusado_porque_o_caminho_e_o_direto() {
        exigeCodigo(() -> OfertaDeCartao.nova(12L, true, "c", 1L, true, "abner@exemplo.com",
                "abner@exemplo.com", false, 9L, AGORA), CodigoDeErro.OFERTA_PARA_SI_MESMO);
    }

    @Test
    void uma_oferta_pendente_por_cartao_e_email() {
        exigeCodigo(() -> OfertaDeCartao.nova(12L, true, "c", 1L, true, "bia@exemplo.com",
                "abner@exemplo.com", true, 9L, AGORA), CodigoDeErro.OFERTA_JA_PENDENTE);
    }

    @Test
    void quem_recebe_aceita_escolhendo_o_ambiente_e_o_vinculo_guarda_quem_trouxe_e_quem_emprestou() {
        OfertaDeCartao.Aceite aceite = pendente().aceitaPor("bia@exemplo.com", 20L, 30L, true,
                false, DEPOIS);

        assertThat(aceite.oferta().situacao()).isEqualTo(SituacaoDaOferta.ACEITA);
        assertThat(aceite.oferta().respondidaEm()).isEqualTo(DEPOIS);
        assertThat(aceite.vinculo().meioId()).isEqualTo(12L);
        assertThat(aceite.vinculo().ambienteOrigemId()).isEqualTo(1L);
        assertThat(aceite.vinculo().ambienteDestinoId()).isEqualTo(30L);
        assertThat(aceite.vinculo().criadoPor()).isEqualTo(20L);
        assertThat(aceite.vinculo().emprestadoPor()).isEqualTo(9L);
        assertThat(aceite.vinculo().trazidoPor(20L)).isTrue();
    }

    @Test
    void oferta_de_outro_email_nao_existe_para_quem_responde() {
        exigeCodigo(() -> pendente().aceitaPor("outra@exemplo.com", 20L, 30L, true, false,
                DEPOIS), CodigoDeErro.NAO_ENCONTRADO);
        exigeCodigo(() -> pendente().recusadaPor("outra@exemplo.com", DEPOIS),
                CodigoDeErro.NAO_ENCONTRADO);
    }

    @Test
    void o_ambiente_escolhido_tem_de_ser_um_em_que_quem_aceita_altera_o_dado() {
        exigeCodigo(() -> pendente().aceitaPor("bia@exemplo.com", 20L, 30L, false, false,
                DEPOIS), CodigoDeErro.AMBIENTE_DESTINO_INVALIDO);
        exigeCodigo(() -> pendente().aceitaPor("bia@exemplo.com", 20L, 1L, true, false,
                DEPOIS), CodigoDeErro.AMBIENTE_DESTINO_INVALIDO);
    }

    @Test
    void aceitar_para_um_ambiente_que_ja_recebeu_o_cartao_e_recusado() {
        exigeCodigo(() -> pendente().aceitaPor("bia@exemplo.com", 20L, 30L, true, true,
                DEPOIS), CodigoDeErro.COMPARTILHAMENTO_JA_EXISTE);
    }

    @Test
    void a_oferta_e_resposta_unica() {
        OfertaDeCartao recusada = pendente().recusadaPor("bia@exemplo.com", DEPOIS);
        assertThat(recusada.situacao()).isEqualTo(SituacaoDaOferta.RECUSADA);

        exigeCodigo(() -> recusada.aceitaPor("bia@exemplo.com", 20L, 30L, true, false, DEPOIS),
                CodigoDeErro.OFERTA_NAO_PENDENTE);
        exigeCodigo(() -> recusada.canceladaPor(1L, true, DEPOIS),
                CodigoDeErro.OFERTA_NAO_PENDENTE);
    }

    @Test
    void so_o_dono_da_origem_cancela() {
        assertThat(pendente().canceladaPor(1L, true, DEPOIS).situacao())
                .isEqualTo(SituacaoDaOferta.CANCELADA);

        exigeCodigo(() -> pendente().canceladaPor(1L, false, DEPOIS), CodigoDeErro.SEM_PERMISSAO);
        exigeCodigo(() -> pendente().canceladaPor(4L, true, DEPOIS), CodigoDeErro.NAO_ENCONTRADO);
    }
}
