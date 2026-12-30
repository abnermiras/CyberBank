package br.com.cyberbank.importacao.persistencia;

import java.time.LocalDate;

import br.com.cyberbank.importacao.dominio.LinhaImportada;
import br.com.cyberbank.importacao.dominio.MeioDoExtrato;
import br.com.cyberbank.importacao.dominio.ParcelaLida;
import br.com.cyberbank.importacao.dominio.TipoDeLinhaImportada;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "linha_importada")
public class LinhaImportadaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "documento_id", nullable = false)
    private Long documentoId;

    @Column(nullable = false)
    private int posicao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoDeLinhaImportada tipo;

    @Column
    private String chave;

    @Column
    private String codigo;

    @Column
    private LocalDate data;

    @Column(nullable = false)
    private String descricao;

    @Column(name = "valor_centavos", nullable = false)
    private long valorCentavos;

    @Enumerated(EnumType.STRING)
    @Column
    private MeioDoExtrato meio;

    @Column(name = "parcela_numero")
    private Short parcelaNumero;

    @Column(name = "parcela_de")
    private Short parcelaDe;

    @Column(name = "parcela_texto")
    private String parcelaTexto;

    @Column
    private String compra;

    @Column(nullable = false)
    private boolean ignorada;

    protected LinhaImportadaEntity() {
    }

    LinhaImportadaEntity(Long ambienteId, Long documentoId, LinhaImportada linha) {
        this.ambienteId = ambienteId;
        this.documentoId = documentoId;
        this.posicao = linha.posicao();
        this.tipo = linha.tipo();
        this.chave = linha.chave();
        this.codigo = linha.codigo();
        this.data = linha.data();
        this.descricao = linha.descricao();
        this.valorCentavos = linha.valorCentavos();
        this.meio = linha.meio();
        if (linha.parcela() != null) {
            this.parcelaNumero = (short) linha.parcela().numero();
            this.parcelaDe = (short) linha.parcela().de();
            this.parcelaTexto = linha.parcela().textoBase();
        }
        this.compra = linha.compra();
        this.ignorada = linha.ignorada();
    }

    Long documentoId() {
        return documentoId;
    }

    LinhaImportada paraDominio() {
        return new LinhaImportada(posicao, tipo, chave, codigo, data, descricao, valorCentavos,
                meio, parcelaNumero == null ? null
                        : new ParcelaLida(parcelaNumero, parcelaDe, parcelaTexto),
                compra, ignorada);
    }
}
