package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;

import br.com.cyberbank.importacao.dominio.DecisaoDoExtrato;
import br.com.cyberbank.importacao.dominio.RascunhoDeExtrato;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rascunho_de_extrato")
public class RascunhoDeExtratoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(nullable = false)
    private String chave;

    @Enumerated(EnumType.STRING)
    @Column
    private DecisaoDoExtrato decisao;

    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(name = "outra_conta_id")
    private Long outraContaId;

    @Column
    private String descricao;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected RascunhoDeExtratoEntity() {
    }

    RascunhoDeExtratoEntity(Long ambienteId, String chave) {
        this.ambienteId = ambienteId;
        this.chave = chave;
    }

    void copiar(Long novaContaId, RascunhoDeExtrato rascunho, Instant agora) {
        this.contaId = novaContaId;
        this.categoriaId = rascunho.categoriaId();
        this.decisao = rascunho.decisao();
        this.outraContaId = rascunho.outraContaId();
        this.descricao = rascunho.descricao();
        this.atualizadoEm = agora;
    }

    RascunhoDeExtrato paraDominio() {
        return new RascunhoDeExtrato(chave, decisao, categoriaId, outraContaId, descricao);
    }
}
