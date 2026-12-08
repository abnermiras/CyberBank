package br.com.cyberbank.importacao.dominio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record FaturaOfxLida(
        PerfilDeOfx perfil,
        LocalDate de,
        LocalDate ate,
        ConferenciaDaFatura conferencia,
        List<LinhaDeFaturaOfx> itens,
        List<PagamentoLido> pagamentos) {

    public FaturaOfxLida {
        itens = List.copyOf(itens);
        pagamentos = List.copyOf(pagamentos);
    }

    public static FaturaOfxLida de(ExtratoOfx extrato, PerfilDeOfx perfil, Long contaId,
            Long totalInformado) {

        int sinal = perfil.inverteOSinal(extrato.transacoes()) ? -1 : 1;
        Long saldo = extrato.saldoCentavos() == null ? null : sinal * extrato.saldoCentavos();

        List<LinhaDeFaturaOfx> itens = new ArrayList<>();
        List<PagamentoLido> pagamentos = new ArrayList<>();
        Map<String, Integer> ocorrencias = new HashMap<>();
        long soma = 0;

        for (TransacaoOfx transacao : extrato.transacoes()) {
            long valor = sinal * transacao.valorCentavos();
            String descricao = TextoNormalizado.semEspacoDuplicado(transacao.descricao());

            if (perfil.ehPagamento(descricao, valor)) {
                pagamentos.add(new PagamentoLido(transacao.data(), descricao, valor));
                continue;
            }

            String normalizada = TextoNormalizado.de(descricao);
            int ocorrencia = ocorrencias.merge(transacao.data() + "|" + valor + "|" + normalizada,
                    1, Integer::sum);
            String chave = TextoNormalizado.chave(contaId, transacao.data(), valor, normalizada,
                    ocorrencia);

            Optional<ParcelaLida> parcela = valor < 0 ? perfil.parcelaEm(descricao)
                    : Optional.empty();
            String compra = parcela
                    .map(lida -> TextoNormalizado.chave(contaId,
                            TextoNormalizado.de(lida.textoBase()), lida.de()))
                    .orElse(null);

            itens.add(new LinhaDeFaturaOfx(chave, transacao.data(), descricao, valor,
                    parcela.orElse(null), compra));
            soma += valor;
        }

        ConferenciaDaFatura conferencia = ConferenciaDaFatura.de(soma, saldo, totalInformado);
        return conferencia.conferida()
                ? new FaturaOfxLida(perfil, extrato.de(), extrato.ate(), conferencia, itens,
                        pagamentos)
                : new FaturaOfxLida(perfil, extrato.de(), extrato.ate(), conferencia, List.of(),
                        List.of());
    }
}
