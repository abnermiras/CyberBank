package br.com.cyberbank.importacao.aplicacao;

import java.util.List;

import br.com.cyberbank.importacao.dominio.DocumentoLido;
import br.com.cyberbank.importacao.dominio.ItemImportado;

public record LeituraDeDocumento(
        DocumentoLido documento,
        List<ItemImportado> itensParaDecidir,
        long valorJaLancado) {
}
