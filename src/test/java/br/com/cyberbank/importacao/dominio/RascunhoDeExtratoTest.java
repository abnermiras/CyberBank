package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato.Acao;

import org.junit.jupiter.api.Test;

class RascunhoDeExtratoTest {

    private static final RascunhoDeExtrato VAZIO =
            RascunhoDeExtrato.vazio("0123456789abcdef0123456789abcdef");

    @Test
    void cada_decisao_substitui_a_anterior_e_mantem_a_descricao() {
        RascunhoDeExtrato classificada = VAZIO
                .aplicando(Acao.DESCREVER, null, null, "  Padaria  ")
                .aplicando(Acao.CLASSIFICAR, 7L, null, null);
        RascunhoDeExtrato transferida = classificada.aplicando(Acao.TRANSFERIR, null, 9L, null);

        assertThat(classificada.decisao()).isEqualTo(DecisaoDoExtrato.LANCAR);
        assertThat(classificada.categoriaId()).isEqualTo(7L);
        assertThat(transferida.categoriaId()).isNull();
        assertThat(transferida.outraContaId()).isEqualTo(9L);
        assertThat(transferida.descricao()).isEqualTo("Padaria");
        assertThat(transferida.aplicando(Acao.ADIAR, null, null, null).outraContaId()).isNull();
    }

    @Test
    void limpar_sem_descricao_deixa_o_rascunho_sem_escolha() {
        assertThat(VAZIO.aplicando(Acao.IGNORAR, null, null, null).semEscolha()).isFalse();
        assertThat(VAZIO.aplicando(Acao.IGNORAR, null, null, null)
                .aplicando(Acao.LIMPAR, null, null, null).semEscolha()).isTrue();
    }

    @Test
    void classificar_pede_categoria_transferir_pede_conta_e_a_descricao_tem_limite() {
        assertThatThrownBy(() -> VAZIO.aplicando(Acao.CLASSIFICAR, null, null, null))
                .isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> VAZIO.aplicando(Acao.TRANSFERIR, null, null, null))
                .isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> VAZIO.aplicando(Acao.DESCREVER, null, null, "x".repeat(201)))
                .isInstanceOf(ValidacaoException.class);
    }
}
