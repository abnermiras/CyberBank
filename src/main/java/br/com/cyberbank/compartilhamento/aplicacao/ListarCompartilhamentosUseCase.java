package br.com.cyberbank.compartilhamento.aplicacao;

import java.util.List;

import br.com.cyberbank.ambiente.dominio.Ambiente;
import br.com.cyberbank.ambiente.dominio.AmbienteRepository;
import br.com.cyberbank.compartilhamento.dominio.Compartilhamento;
import br.com.cyberbank.compartilhamento.dominio.CompartilhamentoRepository;
import br.com.cyberbank.comum.erro.CodigoDeErro;
import br.com.cyberbank.comum.erro.RegraDeDominioException;
import br.com.cyberbank.conta.dominio.ContaRepository;
import br.com.cyberbank.meio.dominio.MeioRepository;
import br.com.cyberbank.usuario.dominio.Usuario;
import br.com.cyberbank.usuario.dominio.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListarCompartilhamentosUseCase {

    private final CompartilhamentoRepository compartilhamentos;
    private final ContaRepository contas;
    private final MeioRepository meios;
    private final AmbienteRepository ambientes;
    private final UsuarioRepository usuarios;

    public ListarCompartilhamentosUseCase(CompartilhamentoRepository compartilhamentos,
            ContaRepository contas, MeioRepository meios, AmbienteRepository ambientes,
            UsuarioRepository usuarios) {
        this.compartilhamentos = compartilhamentos;
        this.contas = contas;
        this.meios = meios;
        this.ambientes = ambientes;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public List<DestinoDoCompartilhamento> executar(Long ambienteOrigemId, Long contaId) {
        contas.buscarDoAmbiente(contaId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        return paraDestinos(compartilhamentos.listarDaConta(contaId, ambienteOrigemId));
    }

    @Transactional(readOnly = true)
    public List<DestinoDoCompartilhamento> doCartao(Long ambienteOrigemId, Long meioId) {
        meios.buscarDoAmbiente(meioId, ambienteOrigemId)
                .orElseThrow(() -> new RegraDeDominioException(CodigoDeErro.NAO_ENCONTRADO));

        return paraDestinos(compartilhamentos.listarDoCartao(meioId, ambienteOrigemId));
    }

    private List<DestinoDoCompartilhamento> paraDestinos(List<Compartilhamento> vinculos) {
        return vinculos.stream()
                .map(c -> new DestinoDoCompartilhamento(c.ambienteDestinoId(),
                        ambientes.buscar(c.ambienteDestinoId()).map(Ambiente::nome).orElse(null),
                        c.trazidoPor(c.emprestadoPor()) ? null
                                : usuarios.buscarPorId(c.criadoPor()).map(Usuario::nome)
                                        .orElse(null),
                        c.criadoEm()))
                .toList();
    }
}
