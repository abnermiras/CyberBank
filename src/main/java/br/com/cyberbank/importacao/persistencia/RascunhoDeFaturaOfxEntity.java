package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;

import br.com.cyberbank.importacao.dominio.RascunhoDeFaturaOfx;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rascunho_de_fatura_ofx")
public class RascunhoDeFaturaOfxEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(nullable = false)
    private String chave;

    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(nullable = false)
    private boolean ignorada;

    @Column
    private String descricao;

    @Column(name = "lancar_como_novo", nullable = false)
    private boolean lancarComoNovo;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected RascunhoDeFaturaOfxEntity() {
    }

    RascunhoDeFaturaOfxEntity(Long ambienteId, String chave) {
        this.ambienteId = ambienteId;
        this.chave = chave;
    }

    void copiar(Long novaContaId, RascunhoDeFaturaOfx rascunho, Instant agora) {
        this.contaId = novaContaId;
        this.categoriaId = rascunho.categoriaId();
        this.ignorada = rascunho.ignorada();
        this.descricao = rascunho.descricao();
        this.lancarComoNovo = rascunho.lancarComoNovo();
        this.atualizadoEm = agora;
    }

    RascunhoDeFaturaOfx paraDominio() {
        return new RascunhoDeFaturaOfx(chave, categoriaId, ignorada, descricao, lancarComoNovo);
    }
}
