package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record LoteDeHolerite(
        IdentidadeDeHolerite documento,
        SentidoEscolhido sentido,
        Long meioId,
        Long categoriaId,
        List<LinhaDeHolerite> itens) {

    public record ItemInformado(Integer linha, String descricao, Long valor) {
    }

    public static LoteDeHolerite de(String documento, SentidoEscolhido sentido, Long meioId,
            Long categoriaId, List<ItemInformado> itensInformados) {

        List<ErroDeValidacao> erros = new ArrayList<>();
        if (!IdentidadeDeHolerite.valida(documento)) {
            erros.add(new ErroDeValidacao("documento", "FORMATO",
                    "A identidade do documento não é a de um holerite."));
        }
        if (sentido == null) {
            erros.add(new ErroDeValidacao("sentido", "OBRIGATORIO",
                    "Escolha se é entrada ou saída."));
        }
        if (meioId == null) {
            erros.add(new ErroDeValidacao("meioId", "OBRIGATORIO", "Escolha o meio."));
        }
        if (categoriaId == null) {
            erros.add(new ErroDeValidacao("categoriaId", "OBRIGATORIO", "Escolha a categoria."));
        }

        List<LinhaDeHolerite> itens = new ArrayList<>();
        if (itensInformados == null || itensInformados.isEmpty()) {
            erros.add(new ErroDeValidacao("itens", "OBRIGATORIO", "Marque ao menos um item."));
        } else {
            Set<Integer> linhasVistas = new HashSet<>();
            for (int i = 0; i < itensInformados.size(); i++) {
                ItemInformado item = itensInformados.get(i);
                String campo = "itens[" + i + "].";
                if (item == null) {
                    erros.add(new ErroDeValidacao("itens[" + i + "]", "OBRIGATORIO",
                            "Informe o item."));
                    continue;
                }
                boolean valido = true;
                if (item.linha() == null || item.linha() <= 0) {
                    erros.add(new ErroDeValidacao(campo + "linha", "FORMATO",
                            "A linha é a posição do item no documento, a partir de 1."));
                    valido = false;
                } else if (!linhasVistas.add(item.linha())) {
                    erros.add(new ErroDeValidacao(campo + "linha", "REPETIDA",
                            "A mesma linha veio duas vezes."));
                    valido = false;
                }
                if (item.descricao() == null || item.descricao().isBlank()) {
                    erros.add(new ErroDeValidacao(campo + "descricao", "OBRIGATORIO",
                            "Informe a descrição."));
                    valido = false;
                }
                if (item.valor() == null || item.valor() <= 0) {
                    erros.add(new ErroDeValidacao(campo + "valor", "POSITIVO",
                            "O valor de uma linha do holerite é sempre positivo."));
                    valido = false;
                }
                if (valido) {
                    itens.add(new LinhaDeHolerite(item.linha(), item.descricao().strip(),
                            item.valor()));
                }
            }
        }

        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return new LoteDeHolerite(IdentidadeDeHolerite.de(documento), sentido, meioId,
                categoriaId, List.copyOf(itens));
    }

    public void exigirNenhumaLancada(Set<Integer> linhasLancadas) {
        if (itens.stream().anyMatch(item -> linhasLancadas.contains(item.linha()))) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    public LocalDate dataEvento() {
        return documento.dataPagamento();
    }

    public OrigemDeImportacao origemDe(Long ambienteId, LinhaDeHolerite item, Long lancamentoId) {
        return new OrigemDeImportacao(ambienteId, TipoDeDocumento.HOLERITE, documento.digitos(),
                item.linha(), lancamentoId);
    }
}
