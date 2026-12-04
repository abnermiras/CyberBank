package br.com.cyberbank.comum.erro;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class TratadorDeErros {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);
    private static final String BASE_DO_TIPO = "https://cyberbank/erros/";

    @ExceptionHandler(RegraDeDominioException.class)
    public ProblemDetail regraDeDominio(RegraDeDominioException e) {
        return problema(e.codigo(), null);
    }

    @ExceptionHandler(ValidacaoException.class)
    public ProblemDetail validacao(ValidacaoException e) {
        ProblemDetail problema = problema(CodigoDeErro.VALIDACAO, null);
        problema.setProperty("erros", e.erros());
        return problema;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail corpoInvalido(HttpMessageNotReadableException e) {
        return problema(CodigoDeErro.CORPO_INVALIDO, null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail valorForaDoTipo(MethodArgumentTypeMismatchException e) {
        return problema(CodigoDeErro.CORPO_INVALIDO, null);
    }

    @ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class})
    public ProblemDetail arquivoInvalido(Exception e) {
        return problema(CodigoDeErro.ARQUIVO_INVALIDO, null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail rotaInexistente(NoResourceFoundException e) {
        return problema(CodigoDeErro.NAO_ENCONTRADO, null);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail inesperado(Exception e) {
        String ocorrencia = UUID.randomUUID().toString();
        LOG.error("Falha inesperada. ocorrencia={}", ocorrencia, e);

        ProblemDetail problema = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        problema.setType(URI.create(BASE_DO_TIPO + "ERRO_INTERNO"));
        problema.setTitle("Falha nossa");
        problema.setProperty("codigo", "ERRO_INTERNO");
        problema.setProperty("ocorrencia", ocorrencia);
        return problema;
    }

    private ProblemDetail problema(CodigoDeErro codigo, List<ErroDeValidacao> erros) {
        ProblemDetail problema = ProblemDetail.forStatus(codigo.status());
        problema.setType(URI.create(BASE_DO_TIPO + codigo.name()));
        problema.setTitle(codigo.titulo());
        problema.setProperty("codigo", codigo.name());
        if (erros != null) {
            problema.setProperty("erros", erros);
        }
        return problema;
    }
}
