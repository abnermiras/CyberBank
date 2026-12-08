package br.com.cyberbank.importacao.dominio;

public record ConferenciaDaFatura(Situacao situacao, Por por, long somaLidaCentavos,
                                  Long totalCentavos) {

    public enum Situacao { CONFERIDA, TOTAL_NECESSARIO, NAO_CONFERE }

    public enum Por { ARQUIVO, USUARIO }

    public boolean conferida() {
        return situacao == Situacao.CONFERIDA;
    }

    static ConferenciaDaFatura de(long somaComSinal, Long saldoDoArquivo, Long totalInformado) {
        long somaLida = -somaComSinal;
        if (saldoDoArquivo != null && saldoDoArquivo == somaComSinal) {
            return new ConferenciaDaFatura(Situacao.CONFERIDA, Por.ARQUIVO, somaLida, somaLida);
        }
        if (totalInformado == null) {
            return new ConferenciaDaFatura(Situacao.TOTAL_NECESSARIO, null, somaLida,
                    saldoDoArquivo == null ? null : -saldoDoArquivo);
        }
        return totalInformado == somaLida
                ? new ConferenciaDaFatura(Situacao.CONFERIDA, Por.USUARIO, somaLida, totalInformado)
                : new ConferenciaDaFatura(Situacao.NAO_CONFERE, null, somaLida, totalInformado);
    }
}
