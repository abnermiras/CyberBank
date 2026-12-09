package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx.Acao;

import org.junit.jupiter.api.Test;

class RascunhoDeFaturaOfxTest {

    private static final String CHAVE = "0123456789abcdef0123456789abcdef";

    @Test
    void classificar_e_ignorar_se_excluem() {
        RascunhoDeFaturaOfx classificada = RascunhoDeFaturaOfx.vazio(CHAVE)
                .aplicando(Acao.CLASSIFICAR, 7L, null);
        RascunhoDeFaturaOfx ignorada = classificada.aplicando(Acao.IGNORAR, null, null);

        assertThat(classificada.categoriaId()).isEqualTo(7L);
        assertThat(ignorada.ignorada()).isTrue();
        assertThat(ignorada.categoriaId()).isNull();
        assertThat(ignorada.aplicando(Acao.CLASSIFICAR, 8L, null).ignorada()).isFalse();
    }

    @Test
    void limpar_sem_outra_escolha_deixa_o_rascunho_vazio() {
        RascunhoDeFaturaOfx limpa = RascunhoDeFaturaOfx.vazio(CHAVE)
                .aplicando(Acao.CLASSIFICAR, 7L, null)
                .aplicando(Acao.LIMPAR, null, null);

        assertThat(limpa.semEscolha()).isTrue();
    }

    @Test
    void descricao_editada_fica_e_em_branco_volta_a_do_arquivo() {
        RascunhoDeFaturaOfx descrita = RascunhoDeFaturaOfx.vazio(CHAVE)
                .aplicando(Acao.DESCREVER, null, "  Padaria  ");

        assertThat(descrita.descricao()).isEqualTo("Padaria");
        assertThat(descrita.aplicando(Acao.DESCREVER, null, " ").descricao()).isNull();
    }

    @Test
    void classificar_sem_categoria_e_chave_invalida_sao_recusados() {
        assertThatThrownBy(() -> RascunhoDeFaturaOfx.vazio(CHAVE)
                .aplicando(Acao.CLASSIFICAR, null, null))
                .isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> RascunhoDeFaturaOfx.chavesDoPedido(1L, List.of("xyz"),
                Acao.IGNORAR))
                .isInstanceOf(ValidacaoException.class);
    }
}
