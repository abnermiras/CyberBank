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

public record LoteDeHolerite(List<Linha> linhas) {

    public record LinhaInformada(String documento, Integer linha, String descricao, Long valor,
                                 SentidoEscolhido sentido, Long categoriaId, Long meioId) {
    }

    public record Linha(IdentidadeDeHolerite documento, int linha, String descricao,
                        long valorCentavos, SentidoEscolhido sentido, Long categoriaId,
                        Long meioId) {

        public LocalDate dataEvento() {
            return documento.dataPagamento();
        }
    }

    private record Posicao(String documento, int linha) {
    }

    public static LoteDeHolerite de(List<LinhaInformada> informadas) {
        List<ErroDeValidacao> erros = new ArrayList<>();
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
                    linhas.add(new Linha(IdentidadeDeHolerite.de(informada.documento()),
                            informada.linha(), informada.descricao().strip(), informada.valor(),
                            informada.sentido(), informada.categoriaId(), informada.meioId()));
                }
            }
        }

        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        exigirSentidosQueFecham(linhas);
        return new LoteDeHolerite(List.copyOf(linhas));
    }

    private static List<ErroDeValidacao> errosDe(LinhaInformada informada, String campo,
            Set<Posicao> vistas) {
        List<ErroDeValidacao> erros = new ArrayList<>();
        boolean documentoValido = IdentidadeDeHolerite.valida(informada.documento());
        if (!documentoValido) {
            erros.add(new ErroDeValidacao(campo + "documento", "FORMATO",
                    "A identidade do documento não é a de um holerite."));
        }
        if (informada.linha() == null || informada.linha() <= 0) {
            erros.add(new ErroDeValidacao(campo + "linha", "FORMATO",
                    "A linha é a posição do item no documento, a partir de 1."));
        } else if (documentoValido
                && !vistas.add(new Posicao(informada.documento(), informada.linha()))) {
            erros.add(new ErroDeValidacao(campo + "linha", "REPETIDA",
                    "A mesma linha veio duas vezes."));
        }
        if (informada.descricao() == null || informada.descricao().isBlank()) {
            erros.add(new ErroDeValidacao(campo + "descricao", "OBRIGATORIO",
                    "Informe a descrição."));
        }
        if (informada.valor() == null || informada.valor() <= 0) {
            erros.add(new ErroDeValidacao(campo + "valor", "POSITIVO",
                    "O valor de uma linha do holerite é sempre positivo."));
        }
        if (informada.sentido() == null) {
            erros.add(new ErroDeValidacao(campo + "sentido", "OBRIGATORIO",
                    "Escolha se é entrada ou saída."));
        }
        if (informada.categoriaId() == null) {
            erros.add(new ErroDeValidacao(campo + "categoriaId", "OBRIGATORIO",
                    "Escolha a categoria."));
        }
        if (informada.meioId() == null) {
            erros.add(new ErroDeValidacao(campo + "meioId", "OBRIGATORIO", "Escolha o meio."));
        }
        return erros;
    }

    private static void exigirSentidosQueFecham(List<Linha> linhas) {
        Map<IdentidadeDeHolerite, List<Linha>> porDocumento =
                linhas.stream().collect(Collectors.groupingBy(Linha::documento));
        porDocumento.forEach((documento, doDocumento) -> {
            if (soma(doDocumento, SentidoEscolhido.ENTRADA) > documento.totalVencimentos()
                    || soma(doDocumento, SentidoEscolhido.SAIDA) > documento.totalDescontos()) {
                throw new RegraDeDominioException(CodigoDeErro.SENTIDO_NAO_CONFERE);
            }
        });
    }

    private static long soma(List<Linha> linhas, SentidoEscolhido sentido) {
        return linhas.stream().filter(linha -> linha.sentido() == sentido)
                .mapToLong(Linha::valorCentavos).sum();
    }

    public Set<String> documentos() {
        return linhas.stream().map(linha -> linha.documento().digitos())
                .collect(Collectors.toSet());
    }

    public Set<Long> meios() {
        return linhas.stream().map(Linha::meioId).collect(Collectors.toSet());
    }

    public void exigirNenhumaLancada(Map<String, Set<Integer>> lancadasPorDocumento) {
        if (linhas.stream().anyMatch(linha -> lancadasPorDocumento
                .getOrDefault(linha.documento().digitos(), Set.of())
                .contains(linha.linha()))) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
    }

    public OrigemDeImportacao origemDe(Long ambienteId, Linha linha, Long lancamentoId) {
        return new OrigemDeImportacao(ambienteId, TipoDeDocumento.HOLERITE,
                linha.documento().digitos(), linha.linha(), lancamentoId);
    }
}
