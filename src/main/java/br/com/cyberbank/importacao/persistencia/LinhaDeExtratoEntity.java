package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "linha_de_extrato")
public class LinhaDeExtratoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Column(nullable = false)
    private String chave;

    @Column(nullable = false)
    private boolean ignorada;

    @Column(nullable = false)
    private boolean casada;

    @Column(name = "criado_em", insertable = false, updatable = false)
    private Instant criadoEm;

    protected LinhaDeExtratoEntity() {
    }

    LinhaDeExtratoEntity(Long ambienteId, Long contaId, String chave, boolean ignorada,
            boolean casada) {
        this.ambienteId = ambienteId;
        this.contaId = contaId;
        this.chave = chave;
        this.ignorada = ignorada;
        this.casada = casada;
    }

    Long id() {
        return id;
    }
}
