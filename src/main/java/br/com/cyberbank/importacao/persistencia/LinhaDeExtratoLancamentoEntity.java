package br.com.cyberbank.importacao.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "linha_de_extrato_lancamento")
public class LinhaDeExtratoLancamentoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "linha_id", nullable = false)
    private Long linhaId;

    @Column(name = "lancamento_id", nullable = false)
    private Long lancamentoId;

    protected LinhaDeExtratoLancamentoEntity() {
    }

    LinhaDeExtratoLancamentoEntity(Long ambienteId, Long linhaId, Long lancamentoId) {
        this.ambienteId = ambienteId;
        this.linhaId = linhaId;
        this.lancamentoId = lancamentoId;
    }
}
