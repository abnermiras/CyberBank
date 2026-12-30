package br.com.cyberbank.importacao.aplicacao;

import java.util.List;

import br.com.cyberbank.importacao.dominio.LinhaImportada;
import br.com.cyberbank.lancamento.dominio.Sentido;

public record LinhaResolvida(LinhaImportada linha, DestinoDaLinha destino,
                             List<LancamentoDaLinha> lancamentos) {

    public record LancamentoDaLinha(Long id, String descricao, Long categoriaId, String categoria,
                                    Sentido sentido, long valorCentavos) {
    }
}
