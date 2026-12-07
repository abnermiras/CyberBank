package br.com.cyberbank.lancamento.aplicacao;

import java.util.HashMap;
import java.util.Map;

import br.com.cyberbank.categoria.aplicacao.ListarCategoriasUseCase;
import br.com.cyberbank.categoria.dominio.ArvoreDeCategorias;
import br.com.cyberbank.categoria.dominio.Categoria;
import br.com.cyberbank.lancamento.dominio.RelatorioDoMes.CategoriaDoRelatorio;
import br.com.cyberbank.lancamento.dominio.Sentido;

import org.springframework.stereotype.Component;

@Component
public class CategoriasDoRelatorio {

    private final ListarCategoriasUseCase listarCategorias;

    public CategoriasDoRelatorio(ListarCategoriasUseCase listarCategorias) {
        this.listarCategorias = listarCategorias;
    }

    public Map<Long, CategoriaDoRelatorio> doAmbiente(Long ambienteId) {
        Map<Long, CategoriaDoRelatorio> mapa = new HashMap<>();
        for (ArvoreDeCategorias.No raiz : listarCategorias.executar(ambienteId, true, true)) {
            mapa.put(raiz.categoria().id(), paraRelatorio(raiz.categoria(), raiz.categoria().id()));
            for (ArvoreDeCategorias.No filha : raiz.filhas()) {
                mapa.put(filha.categoria().id(),
                        paraRelatorio(filha.categoria(), raiz.categoria().id()));
            }
        }
        return mapa;
    }

    private static CategoriaDoRelatorio paraRelatorio(Categoria categoria, Long raizId) {
        return new CategoriaDoRelatorio(
                categoria.id(), raizId, categoria.nome(),
                categoria.cor() == null ? null : categoria.cor().name(),
                Sentido.valueOf(categoria.sentido().name()),
                categoria.sistema());
    }
}
