package br.com.cyberbank.importacao.dominio;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;

public record DocumentoImportado(
        Long id,
        Long contaId,
        TipoDeDocumento fonte,
        String identidade,
        String competencia,
        LocalDate vencimento,
        String perfil,
        LocalDate de,
        LocalDate ate,
        ConferenciaDaFatura.Por conferidoPor,
        Long totalCentavos,
        Long saldoInicialCentavos,
        Long saldoFinalCentavos,
        long rendimentoForaCentavos,
        Instant lidoEm,
        List<LinhaImportada> linhas) {

    public DocumentoImportado {
        linhas = List.copyOf(linhas);
    }

    public static DocumentoImportado de(Long contaId, DocumentoLido lido, Instant agora) {
        return new DocumentoImportado(null, contaId, lido.tipo(), lido.identidade(),
                lido.competencia(), lido.vencimento(), null, null, null, null, null, null, null, 0,
                agora, lido.itens().stream().map(LinhaImportada::de).toList());
    }

    public static DocumentoImportado de(Long contaId, HoleriteLido lido, Instant agora) {
        return new DocumentoImportado(null, contaId, TipoDeDocumento.HOLERITE,
                lido.identidade().digitos(), null, null, null, null, null, null, null, null, null,
                0, agora, lido.itens().stream().map(LinhaImportada::de).toList());
    }

    public static DocumentoImportado de(Long contaId, FaturaOfxLida lida, Instant agora) {
        List<LinhaImportada> linhas = new ArrayList<>();
        lida.itens().forEach(item -> linhas.add(LinhaImportada.de(linhas.size() + 1, item)));
        lida.pagamentos().forEach(pagamento ->
                linhas.add(LinhaImportada.de(linhas.size() + 1, pagamento)));
        return new DocumentoImportado(null, contaId, TipoDeDocumento.OFX_CARTAO, null, null, null,
                lida.perfil().name(), lida.de(), lida.ate(), lida.conferencia().por(),
                lida.conferencia().totalCentavos(), null, null, 0, agora, linhas);
    }

    public static DocumentoImportado de(Long contaId, ExtratoDeContaLido lido, Instant agora) {
        List<LinhaImportada> linhas = new ArrayList<>();
        lido.linhas().forEach(linha -> linhas.add(LinhaImportada.de(linhas.size() + 1, linha)));
        return new DocumentoImportado(null, contaId, TipoDeDocumento.OFX_CONTA, null, null, null,
                lido.perfil().name(), lido.de(), lido.ate(), null, null,
                lido.saldoInicialCentavos(), lido.saldoFinalCentavos(),
                lido.rendimentoForaCentavos(), agora, linhas);
    }

    public DocumentoLido comoBoleto() {
        return new DocumentoLido(fonte, new LinhaDigitavel(identidade), null, competencia,
                vencimento, linhas.stream()
                        .map(linha -> new ItemImportado(linha.posicao(), linha.descricao(),
                                linha.valorCentavos()))
                        .toList());
    }

    public HoleriteLido comoHolerite() {
        IdentidadeDeHolerite lida = IdentidadeDeHolerite.de(identidade);
        return new HoleriteLido(lida, lida.liquidoCentavos(), linhas.stream()
                .map(linha -> new LinhaDeHolerite(linha.posicao(), linha.codigo(),
                        linha.descricao(), linha.valorCentavos()))
                .toList());
    }

    public FaturaOfxLida comoFatura() {
        return new FaturaOfxLida(PerfilDeOfx.valueOf(perfil), de, ate,
                new ConferenciaDaFatura(ConferenciaDaFatura.Situacao.CONFERIDA, conferidoPor,
                        totalCentavos, totalCentavos),
                linhasQueSeResolvem().stream()
                        .map(linha -> new LinhaDeFaturaOfx(linha.chave(), linha.data(),
                                linha.descricao(), linha.valorCentavos(), linha.parcela(),
                                linha.compra()))
                        .toList(),
                linhas.stream()
                        .filter(linha -> !linha.tipo().seResolve())
                        .map(linha -> new PagamentoLido(linha.data(), linha.descricao(),
                                linha.valorCentavos()))
                        .toList());
    }

    public ExtratoDeContaLido comoExtrato() {
        return new ExtratoDeContaLido(PerfilDeExtrato.valueOf(perfil), de, ate,
                saldoInicialCentavos, saldoFinalCentavos, rendimentoForaCentavos,
                linhas.stream()
                        .map(linha -> new LinhaDeExtrato(linha.chave(), linha.data(),
                                linha.descricao(), linha.valorCentavos(),
                                linha.tipo().noExtrato(), linha.meio()))
                        .toList());
    }

    public List<LinhaImportada> linhasQueSeResolvem() {
        return linhas.stream().filter(linha -> linha.tipo().seResolve()).toList();
    }

    public List<String> chaves() {
        return linhas.stream().map(LinhaImportada::chave).filter(Objects::nonNull).toList();
    }

    public String referencia() {
        return switch (fonte) {
            case BOLETO_CONDOMINIO_NEON -> competencia;
            case HOLERITE -> IdentidadeDeHolerite.de(identidade).mesDeReferencia();
            case OFX_CARTAO, OFX_CONTA -> null;
        };
    }

    public LocalDate data() {
        return switch (fonte) {
            case BOLETO_CONDOMINIO_NEON -> vencimento;
            case HOLERITE -> IdentidadeDeHolerite.de(identidade).dataPagamento();
            case OFX_CARTAO, OFX_CONTA -> null;
        };
    }

    public LocalDate ordem() {
        return data() != null ? data() : ate != null ? ate : LocalDate.EPOCH;
    }

    public Long valorCentavos() {
        return switch (fonte) {
            case BOLETO_CONDOMINIO_NEON -> new LinhaDigitavel(identidade).valorCentavos();
            case HOLERITE -> IdentidadeDeHolerite.de(identidade).liquidoCentavos();
            case OFX_CARTAO -> totalCentavos;
            case OFX_CONTA -> saldoFinalCentavos;
        };
    }

    public DocumentoImportado noLugarDe(DocumentoImportado anterior) {
        Set<Integer> ignoradas = anterior.linhas.stream()
                .filter(LinhaImportada::ignorada)
                .map(LinhaImportada::posicao)
                .collect(Collectors.toSet());
        return new DocumentoImportado(anterior.id, contaId, fonte, identidade, competencia,
                vencimento, perfil, de, ate, conferidoPor, totalCentavos, saldoInicialCentavos,
                saldoFinalCentavos, rendimentoForaCentavos, lidoEm,
                linhas.stream()
                        .map(linha -> linha.comIgnorada(ignoradas.contains(linha.posicao())))
                        .toList());
    }

    public Set<Integer> posicoesParaIgnorar(Collection<Integer> pedidas, Boolean ignorada,
            Set<Integer> lancadas) {
        if (fonte == TipoDeDocumento.OFX_CARTAO || fonte == TipoDeDocumento.OFX_CONTA) {
            throw new RegraDeDominioException(CodigoDeErro.DOCUMENTO_DE_OUTRO_TIPO);
        }
        List<ErroDeValidacao> erros = new ArrayList<>();
        if (ignorada == null) {
            erros.add(new ErroDeValidacao("ignorada", "OBRIGATORIO",
                    "Diga se é para ignorar ou desfazer."));
        }
        Set<Integer> existentes = linhas.stream().map(LinhaImportada::posicao)
                .collect(Collectors.toSet());
        if (pedidas == null || pedidas.isEmpty()) {
            erros.add(new ErroDeValidacao("linhas", "OBRIGATORIO", "Marque ao menos uma linha."));
        } else if (pedidas.stream().anyMatch(pedida -> !existentes.contains(pedida))) {
            erros.add(new ErroDeValidacao("linhas", "FORMATO", "A linha não é deste documento."));
        }
        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
        if (ignorada && pedidas.stream().anyMatch(lancadas::contains)) {
            throw new RegraDeDominioException(CodigoDeErro.LINHA_JA_LANCADA);
        }
        return Set.copyOf(pedidas);
    }
}
