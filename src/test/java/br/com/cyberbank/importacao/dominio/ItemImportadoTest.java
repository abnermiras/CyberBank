package br.com.cyberbank.importacao.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ItemImportadoTest {

    @ParameterizedTest
    @CsvSource({
            "'Condomínio 12/2025', 'Condomínio'",
            "'Fundo de reserva 01/2026', 'Fundo de reserva'",
            "'Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0', 'Gás'",
            "'Água 7,0000m³ (Leit.200,0000-207,0000)', 'Água'",
            "'Tx.Leitura 12/2025', 'Tx.Leitura'",
            "'Desconto (pontualidade)', 'Desconto'",
            "'Fdo. de Obras', 'Fdo. de Obras'",
            "'2a via', '2a via'"
    })
    void o_grupo_e_o_texto_antes_do_que_muda_de_um_mes_para_o_outro(String descricao,
            String grupo) {
        assertThat(new ItemImportado(1, descricao, 100).grupo()).isEqualTo(grupo);
    }
}
