package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.importacao.dominio.ChavesDoPedido;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtratoRepository;
import br.com.cyberbank.lancamento.aplicacao.EscolhaDeCategoria;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClassificarLinhasDeExtratoUseCase {

    private final ContaRepository contas;
    private final RascunhoDeExtratoRepository rascunhos;
    private final EscolhaDeCategoria escolhaDeCategoria;
    private final Clock relogio;

    public ClassificarLinhasDeExtratoUseCase(ContaRepository contas,
            RascunhoDeExtratoRepository rascunhos, EscolhaDeCategoria escolhaDeCategoria,
            Clock relogio) {
        this.contas = contas;
        this.rascunhos = rascunhos;
        this.escolhaDeCategoria = escolhaDeCategoria;
        this.relogio = relogio;
    }

    @Transactional
    public List<RascunhoDeExtrato> executar(Long ambienteId, Long contaId, List<String> chaves,
            RascunhoDeExtrato.Acao acao, Long categoriaId, Long outraContaId, String descricao) {

        Set<String> validas = ChavesDoPedido.validas(contaId, chaves, acao);
        Conta conta = LerExtratoOfxUseCase.contaCorrente(contas, ambienteId, contaId);
        if (acao == RascunhoDeExtrato.Acao.CLASSIFICAR) {
            escolhaDeCategoria.exigirEscolhivel(ambienteId, categoriaId, null);
        }
        if (acao == RascunhoDeExtrato.Acao.TRANSFERIR && outraContaId != null) {
            OutraConta.exigir(contas, ambienteId, contaId, outraContaId);
        }

        Map<String, RascunhoDeExtrato> atuais = rascunhos.buscar(ambienteId, validas);
        Instant agora = relogio.instant();
        List<RascunhoDeExtrato> resultado = new ArrayList<>(validas.size());
        for (String chave : validas) {
            RascunhoDeExtrato novo = atuais.getOrDefault(chave, RascunhoDeExtrato.vazio(chave))
                    .aplicando(acao, categoriaId, outraContaId, descricao);
            if (novo.semEscolha()) {
                rascunhos.apagar(ambienteId, List.of(chave));
            } else {
                rascunhos.salvar(ambienteId, conta.id(), novo, agora);
            }
            resultado.add(novo);
        }
        return List.copyOf(resultado);
    }
}
