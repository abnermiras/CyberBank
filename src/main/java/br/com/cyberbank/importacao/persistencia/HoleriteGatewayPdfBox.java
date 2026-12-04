package br.com.cyberbank.importacao.persistencia;

import java.util.List;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.importacao.dominio.HoleriteGateway;
import br.com.cyberbank.importacao.dominio.HoleriteLido;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class HoleriteGatewayPdfBox implements HoleriteGateway {

    private static final Logger log = LoggerFactory.getLogger(HoleriteGatewayPdfBox.class);

    private final TextoDePdf textoDePdf;

    HoleriteGatewayPdfBox(TextoDePdf textoDePdf) {
        this.textoDePdf = textoDePdf;
    }

    @Override
    public HoleriteLido ler(byte[] arquivo) {
        if (!DocumentoGatewayPdfBox.pareceUmPdfAceitavel(arquivo)) {
            log.info("documento recusado: {}", CodigoDeErro.ARQUIVO_INVALIDO);
            throw new RegraDeDominioException(CodigoDeErro.ARQUIVO_INVALIDO);
        }

        List<String> linhas = List.of();
        try {
            linhas = textoDePdf.linhas(arquivo);
            return QuadroDeHolerite.ler(linhas);
        } catch (RegraDeDominioException recusa) {
            QuadroDeHolerite.rotuloEm(linhas).ifPresentOrElse(
                    rotulo -> log.info("holerite {} recusado: {}", rotulo, recusa.codigo()),
                    () -> log.info("documento recusado: {}", recusa.codigo()));
            throw recusa;
        }
    }
}
