package br.com.cyberbank.compartilhamento.persistencia;

import java.time.Instant;

import br.com.cyberbank.compartilhamento.dominio.SituacaoDaOferta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "oferta_de_cartao")
public class OfertaDeCartaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "meio_id", nullable = false)
    private Long meioId;

    @Column(name = "ambiente_origem_id", nullable = false)
    private Long ambienteOrigemId;

    @Column(nullable = false)
    private String cartao;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SituacaoDaOferta situacao;

    @Column(name = "oferecida_por", nullable = false)
    private Long oferecidaPor;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    @Column(name = "respondida_em")
    private Instant respondidaEm;

    protected OfertaDeCartaoEntity() {
    }

    public OfertaDeCartaoEntity(Long id, Long meioId, Long ambienteOrigemId, String cartao,
            String email, SituacaoDaOferta situacao, Long oferecidaPor, Instant criadaEm,
            Instant respondidaEm) {
        this.id = id;
        this.meioId = meioId;
        this.ambienteOrigemId = ambienteOrigemId;
        this.cartao = cartao;
        this.email = email;
        this.situacao = situacao;
        this.oferecidaPor = oferecidaPor;
        this.criadaEm = criadaEm;
        this.respondidaEm = respondidaEm;
    }

    public Long getId() {
        return id;
    }

    public Long getMeioId() {
        return meioId;
    }

    public Long getAmbienteOrigemId() {
        return ambienteOrigemId;
    }

    public String getCartao() {
        return cartao;
    }

    public String getEmail() {
        return email;
    }

    public SituacaoDaOferta getSituacao() {
        return situacao;
    }

    public Long getOferecidaPor() {
        return oferecidaPor;
    }

    public Instant getCriadaEm() {
        return criadaEm;
    }

    public Instant getRespondidaEm() {
        return respondidaEm;
    }
}
