package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record LoteParaLancar(TipoDeDocumento tipo, Long meioId, List<Linha> linhas) {

    public record LinhaInformada(String documento, Integer linha, String descricao, Long valor,
                                 Long categoriaId) {
    }

    public record Linha(LinhaDigitavel documento, ItemImportado item, Long categoriaId) {
    }

    private record Posicao(String documento, int linha) {
    }

    public static LoteParaLancar de(TipoDeDocumento tipo, Long meioId,
            List<LinhaInformada> informadas) {

        List<ErroDeValidacao> erros = new ArrayList<>();
        if (tipo == null) {
            erros.add(new ErroDeValidacao("tipo", "OBRIGATORIO", "Escolha o tipo do documento."));
        }
        if (meioId == null) {
            erros.add(new ErroDeValidacao("meioId", "OBRIGATORIO", "Escolha a conta."));
        }

        List<Linha> linhas = new ArrayList<>();
        if (informadas == null || informadas.isEmpty()) {
            erros.add(new ErroDeValidacao("itens", "OBRIGATORIO", "Classifique ao menos um item."));
        } else {
            Set<Posicao> vistas = new HashSet<>();
            for (int i = 0; i < informadas.size(); i++) {
                LinhaInformada informada = informadas.get(i);
                if (informada == null) {
                    erros.add(new ErroDeValidacao("itens[" + i + "]", "OBRIGATORIO",
                            "Informe o item."));
                    continue;
                }
                List<ErroDeValidacao> errosDaLinha =
                        errosDe(informada, "itens[" + i + "].", vistas);
                erros.addAll(errosDaLinha);
                if (errosDaLinha.isEmpty()) {
                    linhas.add(new Linha(LinhaDigitavel.de(informada.documento()),
                            new ItemImportado(informada.linha(), informada.descricao().strip(),
                                    informada.valor()),
                            informada.categoriaId()));
                }
            }
        }

        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        return new LoteParaLancar(tipo, meioId, List.copyOf(linhas));
    }

    private static List<ErroDeValidacao> errosDe(LinhaInformada informada, String campo,
            Set<Posicao> vistas) {
        List<ErroDeValidacao> erros = new ArrayList<>();
        boolean documentoValido = LinhaDigitavel.valida(informada.documento());
        if (!documentoValido) {
            erros.add(new ErroDeValidacao(campo + "documento", "FORMATO",
                    "A identidade do documento não é uma linha digitável válida."));
        }
        if (informada.linha() == null || informada.linha() <= 0) {
            erros.add(new ErroDeValidacao(campo + "linha", "FORMATO",
                    "A linha é a posição do item no documento, a partir de 1."));
        } else if (documentoValido && !vistas.add(new Posicao(
                LinhaDigitavel.de(informada.documento()).digitos(), informada.linha()))) {
            erros.add(new ErroDeValidacao(campo + "linha", "REPETIDA",
                    "A mesma linha veio duas vezes."));
        }
        if (informada.descricao() == null || informada.descricao().isBlank()) {
            erros.add(new ErroDeValidacao(campo + "descricao", "OBRIGATORIO",
                    "Informe a descrição."));
        }
        if (informada.valor() == null || informada.valor() == 0) {
            erros.add(new ErroDeValidacao(campo + "valor", "DIFERENTE_DE_ZERO",
                    "Item sem valor não vira lançamento."));
        }
        if (informada.categoriaId() == null) {
            erros.add(new ErroDeValidacao(campo + "categoriaId", "OBRIGATORIO",
                    "Escolha a categoria."));
        }
        return erros;
    }

    public Set<String> documentos() {
        return linhas.stream().map(linha -> linha.documento().digitos())
                .collect(Collectors.toSet());
    }

    public void exigirNenhumaLancada(Map<String, Set<Integer>> lancadasPorDocumento) {
        if (linhas.stream().anyMatch(linha -> lancadasPorDocumento
                .getOrDefault(linha.documento().digitos(), Set.of())
                .contains(linha.item().linha()))) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    public LocalDate dataEvento(Linha linha, LocalDate hoje) {
        return linha.documento().vencimento(hoje);
    }

    public OrigemDeImportacao origemDe(Long ambienteId, Linha linha, Long lancamentoId) {
        return new OrigemDeImportacao(ambienteId, tipo, linha.documento().digitos(),
                linha.item().linha(), lancamentoId);
    }
}
