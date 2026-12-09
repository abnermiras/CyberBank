package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx;
import br.com.cyberbank.importacao.dominio.RascunhoRepository;
import br.com.cyberbank.lancamento.aplicacao.EscolhaDeCategoria;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClassificarLinhasDeFaturaOfxUseCase {

    private final ContaRepository contas;
    private final RascunhoRepository rascunhos;
    private final EscolhaDeCategoria escolhaDeCategoria;
    private final Clock relogio;

    public ClassificarLinhasDeFaturaOfxUseCase(ContaRepository contas,
            RascunhoRepository rascunhos, EscolhaDeCategoria escolhaDeCategoria, Clock relogio) {
        this.contas = contas;
        this.rascunhos = rascunhos;
        this.escolhaDeCategoria = escolhaDeCategoria;
        this.relogio = relogio;
    }

    @Transactional
    public List<RascunhoDeFaturaOfx> executar(Long ambienteId, Long contaId, List<String> chaves,
            RascunhoDeFaturaOfx.Acao acao, Long categoriaId, String descricao) {

        Set<String> validas = RascunhoDeFaturaOfx.chavesDoPedido(contaId, chaves, acao);
        Conta cartao = LerFaturaOfxUseCase.cartaoDoAmbiente(contas, ambienteId, contaId);
        if (acao == RascunhoDeFaturaOfx.Acao.CLASSIFICAR) {
            escolhaDeCategoria.exigirEscolhivel(ambienteId, categoriaId, null);
        }

        Map<String, RascunhoDeFaturaOfx> atuais = rascunhos.buscar(ambienteId, validas);
        Instant agora = relogio.instant();
        List<RascunhoDeFaturaOfx> resultado = new ArrayList<>(validas.size());
        for (String chave : validas) {
            RascunhoDeFaturaOfx novo = atuais.getOrDefault(chave, RascunhoDeFaturaOfx.vazio(chave))
                    .aplicando(acao, categoriaId, descricao);
            if (novo.semEscolha()) {
                rascunhos.apagar(ambienteId, List.of(chave));
            } else {
                rascunhos.salvar(ambienteId, cartao.id(), novo, agora);
            }
            resultado.add(novo);
        }
        return List.copyOf(resultado);
    }
}
