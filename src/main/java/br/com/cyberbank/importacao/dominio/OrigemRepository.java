package br.com.cyberbank.importacao.dominio;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface OrigemRepository {

    Set<Integer> linhasLancadas(Long ambienteId, TipoDeDocumento fonte, String documento);

    void gravar(OrigemDeImportacao origem);

    Set<String> documentosLancados(Long ambienteId, TipoDeDocumento fonte,
            Collection<String> documentos);

    List<Long> lancamentosDaCompra(Long ambienteId, String compra);

    Set<Long> lancamentosComOrigem(Long ambienteId, Collection<Long> lancamentoIds);

    List<OrigemDeImportacao> documentosDosLancamentos(Long ambienteId,
            Collection<Long> lancamentoIds);

    void gravarDoOfx(Long ambienteId, String chave, String compra, Long lancamentoId);

    void gravarIgnoradaDoOfx(Long ambienteId, String chave);

    Set<String> documentosIgnorados(Long ambienteId, Collection<String> documentos);
}
