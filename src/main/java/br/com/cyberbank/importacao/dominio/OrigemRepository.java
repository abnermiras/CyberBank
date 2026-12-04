package br.com.cyberbank.importacao.dominio;

import java.util.Set;

public interface OrigemRepository {

    Set<Integer> linhasLancadas(Long ambienteId, TipoDeDocumento fonte, String documento);

    void gravar(OrigemDeImportacao origem);
}
