package br.com.cyberbank.importacao.aplicacao;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.ErroDeValidacao;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.comum.erro.ValidacaoException;
import br.com.cyberbank.conta.dominio.Conta;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.conta.dominio.TipoDeConta;
import br.com.cyberbank.importacao.dominio.CasamentoPossivel;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
import br.com.cyberbank.importacao.dominio.EstadoDaLinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.ExtratoDeContaLido;
import br.com.cyberbank.importacao.dominio.ExtratoImportadoRepository;
import br.com.cyberbank.importacao.dominio.LinhaDeExtrato;
import br.com.cyberbank.importacao.dominio.MeioDoExtrato;
import br.com.cyberbank.importacao.dominio.OfxGateway;
import br.com.cyberbank.importacao.dominio.PerfilDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtratoRepository;
import br.com.cyberbank.importacao.dominio.TipoDeDocumento;
import br.com.cyberbank.lancamento.dominio.LancamentoRepository;
import br.com.cyberbank.meio.dominio.Meio;
import br.com.cyberbank.meio.dominio.MeioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LerExtratoOfxUseCase {

    private final OfxGateway ofx;
    private final ContaRepository contas;
    private final MeioRepository meios;
    private final LancamentoRepository lancamentos;
    private final ExtratoImportadoRepository extratos;
    private final RascunhoDeExtratoRepository rascunhos;
    private final ConciliacaoDoExtrato conciliacao;
    private final AberturaPeloExtrato abertura;
    private final LeiturasGuardadas leituras;
    private final LinhasResolvidas resolvidas;
    private final Clock relogio;

    public LerExtratoOfxUseCase(OfxGateway ofx, ContaRepository contas, MeioRepository meios,
            LancamentoRepository lancamentos, ExtratoImportadoRepository extratos,
            RascunhoDeExtratoRepository rascunhos, ConciliacaoDoExtrato conciliacao,
            AberturaPeloExtrato abertura, LeiturasGuardadas leituras,
            LinhasResolvidas resolvidas, Clock relogio) {
        this.ofx = ofx;
        this.contas = contas;
        this.meios = meios;
        this.lancamentos = lancamentos;
        this.extratos = extratos;
        this.rascunhos = rascunhos;
        this.conciliacao = conciliacao;
        this.abertura = abertura;
        this.leituras = leituras;
        this.resolvidas = resolvidas;
        this.relogio = relogio;
    }

    @Transactional
    public LeituraDeExtrato executar(Long ambienteId, Long contaId, PerfilDeExtrato perfil,
            byte[] arquivo) {

        if (contaId == null || perfil == null) {
            throw new ValidacaoException(List.of(new ErroDeValidacao(
                    contaId == null ? "contaId" : "perfil", "OBRIGATORIO",
                    "Escolha a conta e o banco.")));
        }
        contaCorrente(contas, ambienteId, contaId);

        return montar(ambienteId, leituras.guardar(ambienteId, DocumentoImportado.de(contaId,
                ExtratoDeContaLido.de(ofx.ler(arquivo), perfil, contaId), relogio.instant())));
    }

    @Transactional(readOnly = true)
    public LeituraDeExtrato reabrir(Long ambienteId, Long documentoId) {
        DocumentoImportado guardado = leituras.exigir(ambienteId, documentoId,
                TipoDeDocumento.OFX_CONTA);
        correnteAcessivel(contas, ambienteId, guardado.contaId());
        return montar(ambienteId, guardado);
    }

    private LeituraDeExtrato montar(Long ambienteId, DocumentoImportado guardado) {
        Long contaId = guardado.contaId();
        ExtratoDeContaLido lido = guardado.comoExtrato();
        List<String> chaves = lido.linhas().stream().map(LinhaDeExtrato::chave).toList();
        Map<String, EstadoDaLinhaDeExtrato> estados = extratos.estados(ambienteId, chaves);
        List<LinhaDeExtrato> abertas = lido.linhas().stream()
                .filter(linha -> !estados.containsKey(linha.chave()))
                .toList();
        Map<String, CasamentoPossivel> casamentos = CasamentoPossivel.distribuir(abertas,
                conciliacao.possiveis(ambienteId, contaId, lido.de(), lido.ate()));
        Map<String, RascunhoDeExtrato> guardados = rascunhos.buscar(ambienteId, chaves);
        Map<String, Long> meioPorTipo = meios.listarAcessiveis(ambienteId).stream()
                .filter(meio -> contaId.equals(meio.contaId()) && !meio.inativo())
                .collect(Collectors.toMap(meio -> meio.tipo().name(), Meio::id,
                        (primeiro, outro) -> primeiro));

        AberturaPeloExtrato.Proposta proposta = abertura.propor(ambienteId, contaId, lido.de(),
                lido.saldoInicialCentavos()).orElse(null);
        long antes = lancamentos.saldoRealizadoDaConta(contaId, lido.de().minusDays(1));
        long noFim = lancamentos.saldoRealizadoDaConta(contaId, lido.ate());
        if (proposta != null) {
            antes = lido.saldoInicialCentavos();
            noFim += proposta.saldoCentavos();
            if (proposta.diaAtual() != null && !proposta.diaAtual().isAfter(lido.ate())) {
                noFim -= proposta.saldoAtualCentavos();
            }
        }

        return new LeituraDeExtrato(guardado.id(), contaId, lido, proposta, antes, noFim,
                lido.linhas().stream()
                        .map(linha -> new LinhaDoExtratoLida(linha,
                                estados.getOrDefault(linha.chave(),
                                        EstadoDaLinhaDeExtrato.ABERTA),
                                casamentos.get(linha.chave()),
                                meioDe(linha.meio(), meioPorTipo),
                                guardados.getOrDefault(linha.chave(),
                                        RascunhoDeExtrato.vazio(linha.chave()))))
                        .toList(),
                resolvidas.detalhar(ambienteId, guardado,
                        resolvidas.doExtrato(ambienteId, guardado)));
    }

    private static Long meioDe(MeioDoExtrato meio, Map<String, Long> meioPorTipo) {
        return meio == null ? null : meioPorTipo.get(meio.name());
    }

    static Conta contaCorrente(ContaRepository contas, Long ambienteId, Long contaId) {
        Conta conta = correnteAcessivel(contas, ambienteId, contaId);
        conta.exigirAtivaParaLancar();
        return conta;
    }

    static Conta correnteAcessivel(ContaRepository contas, Long ambienteId, Long contaId) {
        Conta conta = contas.buscarAcessivel(contaId, ambienteId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));
        if (conta.tipo() != TipoDeConta.CORRENTE) {
            throw new RegraDeDominioException(CodigoDeErro.CONTA_NAO_E_CORRENTE);
        }
        return conta;
    }
}
