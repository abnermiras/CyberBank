package br.com.cyberbank.importacao.aplicacao;

import java.time.YearMonth;
import java.util.List;

import br.com.cyberbank.importacao.dominio.FaturaOfxLida;

public record LeituraDeFaturaOfx(Long contaId, FaturaOfxLida lida, YearMonth faturaSugerida,
                                 List<FaturaParaImportar> faturas, List<ItemDaFaturaOfx> itens) {
}
