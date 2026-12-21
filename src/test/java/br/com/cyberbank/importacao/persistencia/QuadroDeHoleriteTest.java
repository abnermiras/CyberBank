package br.com.cyberbank.importacao.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.LinhaDeHolerite;

import org.junit.jupiter.api.Test;

class QuadroDeHoleriteTest {

    @Test
    void cada_linha_do_quadro_vira_um_item_com_codigo_descricao_e_valor_na_ordem_do_documento() {
        HoleriteLido lido = QuadroDeHolerite.ler(HoleriteFicticio.padrao().linhas());

        assertThat(lido.itens())
                .extracting(LinhaDeHolerite::linha, LinhaDeHolerite::codigo,
                        LinhaDeHolerite::descricao, LinhaDeHolerite::valorCentavos)
                .containsExactly(
                        tuple(1, "0010", "Salário Base", 500000L),
                        tuple(2, "2821", "Adiant Quinzenal", 200000L),
                        tuple(3, "5500", "IR Retido", 30000L),
                        tuple(4, "5560", "INSS", 45000L));
    }

    @Test
    void referencia_data_de_pagamento_e_totais_vem_do_documento() {
        HoleriteLido lido = QuadroDeHolerite.ler(HoleriteFicticio.padrao().linhas());

        assertThat(lido.referencia()).isEqualTo(YearMonth.of(2027, 3));
        assertThat(lido.dataPagamento()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(lido.totalVencimentos()).isEqualTo(500000L);
        assertThat(lido.totalDescontos()).isEqualTo(275000L);
        assertThat(lido.liquido()).isEqualTo(225000L);
        assertThat(lido.identidade().digitos())
                .isEqualTo("20270331" + "202703" + "000000500000" + "000000275000");
    }

    @Test
    void o_bloco_base_outros_nunca_vira_item() {
        assertThat(QuadroDeHolerite.ler(HoleriteFicticio.padrao().linhas()).itens())
                .extracting(LinhaDeHolerite::descricao)
                .noneMatch(descricao -> descricao.contains("Base IR")
                        || descricao.contains("FGTS") || descricao.contains("Capital"));
    }

    @Test
    void sem_o_bloco_base_outros_o_quadro_termina_no_cabecalho_dos_totais() {
        HoleriteLido lido = QuadroDeHolerite.ler(HoleriteFicticio.padrao().semBase().linhas());

        assertThat(lido.itens()).hasSize(4);
    }

    @Test
    void a_quantidade_sai_da_descricao_inteira_decimal_ou_depois_de_rec() {
        HoleriteLido lido = QuadroDeHolerite.ler(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 113.33 3.000,00",
                "2760 Férias                          Rec 19 1.500,00",
                "0520 13 Salário - Adiantamento 12 500,00",
                "5580 INSS de Ferias 100,00"),
                "TOTAIS 5.000,00 100,00 4.900,00").linhas());

        assertThat(lido.itens()).extracting(LinhaDeHolerite::descricao).containsExactly(
                "Salário Base", "Férias Rec", "13 Salário - Adiantamento", "INSS de Ferias");
    }

    @Test
    void o_holerite_de_decimo_terceiro_se_le_como_qualquer_outro() {
        HoleriteLido lido = QuadroDeHolerite.ler(HoleriteFicticio.padrao().comItens(List.of(
                "0512 13º Salário - 2ª Parcela 12 5.000,00",
                "0517 13º Salário - Média 200,00",
                "0514 Desc. 13º Salário - Adiantamento 2.500,00",
                "5250 IR Retido 13Sal 400,00"),
                "TOTAIS 5.200,00 2.900,00 2.300,00").linhas());

        assertThat(lido.itens()).extracting(LinhaDeHolerite::descricao).containsExactly(
                "13º Salário - 2ª Parcela", "13º Salário - Média",
                "Desc. 13º Salário - Adiantamento", "IR Retido 13Sal");
    }

    @Test
    void soma_das_linhas_diferente_dos_totais_e_recusada() {
        assertNaoConfere(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 200 5.000,00",
                "5500 IR Retido 300,00"),
                "TOTAIS 5.000,00 2.750,00 2.250,00"));
    }

    @Test
    void liquido_diferente_de_vencimentos_menos_descontos_e_recusado() {
        assertNaoConfere(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 200 5.000,00",
                "2821 Adiant Quinzenal 2.000,00",
                "5500 IR Retido 300,00",
                "5560 INSS 450,00"),
                "TOTAIS 5.000,00 2.750,00 2.000,00"));
    }

    @Test
    void linha_estranha_dentro_do_quadro_recusa_a_leitura_inteira() {
        assertNaoConfere(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 200 5.000,00",
                "uma linha que nao e verba",
                "5560 INSS 2.750,00"),
                "TOTAIS 5.000,00 2.750,00 2.250,00"));
    }

    @Test
    void totais_ilegiveis_recusam_a_leitura() {
        assertNaoConfere(HoleriteFicticio.padrao().comItens(List.of(
                "0010 Salário Base 200 5.000,00"),
                "TOTAIS 5.000,00"));
    }

    @Test
    void quadro_sem_linha_nenhuma_e_recusado() {
        assertNaoConfere(HoleriteFicticio.padrao().comItens(List.of(),
                "TOTAIS 0,00 0,00 0,00"));
    }

    @Test
    void sem_o_titulo_nao_e_holerite() {
        assertOutroTipo(HoleriteFicticio.padrao().semTitulo().linhas());
    }

    @Test
    void sem_referencia_ou_sem_data_de_pagamento_nao_e_holerite() {
        assertOutroTipo(HoleriteFicticio.padrao().comReferencia(null).linhas());
        assertOutroTipo(HoleriteFicticio.padrao().comPagamento(null).linhas());
        assertOutroTipo(HoleriteFicticio.padrao()
                .comReferencia("31/marco-que-nao-existe/2027 000").linhas());
        assertOutroTipo(HoleriteFicticio.padrao().comPagamento("31/02/2027 5.000,00/MÊS").linhas());
    }

    @Test
    void o_texto_de_um_boleto_nao_e_holerite() {
        assertOutroTipo(BoletoFicticio.padrao().linhas());
    }

    @Test
    void o_rotulo_do_log_traz_so_a_referencia_e_a_data() {
        assertThat(QuadroDeHolerite.rotuloEm(HoleriteFicticio.padrao().linhas()))
                .contains("03/2027 pago em 31/03/2027");
        assertThat(QuadroDeHolerite.rotuloEm(List.of("nada aqui"))).isEmpty();
    }

    private static void assertNaoConfere(HoleriteFicticio holerite) {
        assertThatThrownBy(() -> QuadroDeHolerite.ler(holerite.linhas()))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo()).isEqualTo(CodigoDeErro.COMPOSICAO_NAO_CONFERE);
    }

    private static void assertOutroTipo(List<String> linhas) {
        assertThatThrownBy(() -> QuadroDeHolerite.ler(linhas))
                .isInstanceOf(RegraDeDominioException.class)
                .extracting(e -> ((RegraDeDominioException) e).codigo()).isEqualTo(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
    }
}
