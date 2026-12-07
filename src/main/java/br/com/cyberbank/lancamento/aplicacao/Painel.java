package br.com.cyberbank.lancamento.aplicacao;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import br.com.cyberbank.lancamento.dominio.ComparacaoComAMedia;
import br.com.cyberbank.lancamento.dominio.Lancamento;
import br.com.cyberbank.lancamento.dominio.RelatorioDoPeriodo.LinhaDeCategoria;

public record Painel(YearMonth de, YearMonth ate, YearMonth foco, LocalDate hoje,
                     List<MesDoPainel> meses, List<LinhaDeCategoria> categorias,
                     ComparacaoComAMedia.Resultado comparacao, List<GastoNoMes> maiores,
                     Long patrimonioNoInicioCentavos) {

    public record MesDoPainel(YearMonth mes, boolean emCurso, long entrouCentavos,
                              long saiuCentavos, long guardouCentavos,
                              Long emCaixaNoFimCentavos, Long guardadoNoFimCentavos,
                              Long patrimonioNoFimCentavos) {

        public long sobrouCentavos() {
            return entrouCentavos - saiuCentavos;
        }
    }

    public record GastoNoMes(Lancamento lancamento, YearMonth competencia) {
    }

    public long entrouCentavos() {
        return meses.stream().mapToLong(MesDoPainel::entrouCentavos).sum();
    }

    public long saiuCentavos() {
        return meses.stream().mapToLong(MesDoPainel::saiuCentavos).sum();
    }

    public long guardouCentavos() {
        return meses.stream().mapToLong(MesDoPainel::guardouCentavos).sum();
    }

    public long sobrouCentavos() {
        return entrouCentavos() - saiuCentavos();
    }

    public Long patrimonioVariacaoCentavos() {
        Long fim = patrimonioNoFimCentavos();
        return fim == null || patrimonioNoInicioCentavos == null
                ? null
                : fim - patrimonioNoInicioCentavos;
    }

    public Long patrimonioNoFimCentavos() {
        return meses.reversed().stream()
                .map(MesDoPainel::patrimonioNoFimCentavos)
                .filter(valor -> valor != null)
                .findFirst()
                .orElse(null);
    }
}
