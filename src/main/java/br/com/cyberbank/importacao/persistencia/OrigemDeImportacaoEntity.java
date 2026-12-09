package br.com.cyberbank.importacao.persistencia;

import br.com.cyberbank.importacao.dominio.TipoDeDocumento;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "origem_de_importacao")
public class OrigemDeImportacaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoDeDocumento fonte;

    @Column(nullable = false)
    private String documento;

    @Column(nullable = false)
    private short linha;

    @Column
    private String compra;

    @Column(name = "lancamento_id")
    private Long lancamentoId;

    @Column(nullable = false)
    private boolean ignorada;

    protected OrigemDeImportacaoEntity() {
    }

    public OrigemDeImportacaoEntity(Long ambienteId, TipoDeDocumento fonte, String documento,
            short linha, Long lancamentoId) {
        this(ambienteId, fonte, documento, linha, null, lancamentoId);
    }

    public OrigemDeImportacaoEntity(Long ambienteId, TipoDeDocumento fonte, String documento,
            short linha, String compra, Long lancamentoId) {
        this.compra = compra;
        this.ambienteId = ambienteId;
        this.fonte = fonte;
        this.documento = documento;
        this.linha = linha;
        this.lancamentoId = lancamentoId;
    }

    public static OrigemDeImportacaoEntity ignoradaDoOfx(Long ambienteId, String chave) {
        OrigemDeImportacaoEntity ignorada = new OrigemDeImportacaoEntity(ambienteId,
                TipoDeDocumento.OFX_CARTAO, chave, (short) 1, null, null);
        ignorada.ignorada = true;
        return ignorada;
    }

    public Long getId() {
        return id;
    }

    public short getLinha() {
        return linha;
    }
}
