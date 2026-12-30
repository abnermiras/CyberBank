package br.com.cyberbank.importacao.aplicacao;

import java.util.List;

import br.com.cyberbank.importacao.dominio.HoleriteLido;
import br.com.cyberbank.importacao.dominio.LinhaDeHolerite;

public record LeituraDeHolerite(
        Long documentoId,
        Long contaId,
        HoleriteLido holerite,
        List<LinhaDeHolerite> itensParaDecidir,
        long valorJaLancado,
        List<LinhaResolvida> resolvidas) {
}
