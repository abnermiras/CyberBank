package br.com.cyberbank.importacao.persistencia;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import br.com.cyberbank.importacao.dominio.ConferenciaDaFatura;
import br.com.cyberbank.importacao.dominio.DocumentoImportado;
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
@Table(name = "documento_importado")
public class DocumentoImportadoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ambiente_id", nullable = false)
    private Long ambienteId;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoDeDocumento fonte;

    @Column
    private String identidade;

    @Column
    private String competencia;

    @Column
    private LocalDate vencimento;

    @Column
    private String perfil;

    @Column(name = "periodo_de")
    private LocalDate de;

    @Column(name = "periodo_ate")
    private LocalDate ate;

    @Enumerated(EnumType.STRING)
    @Column(name = "conferido_por")
    private ConferenciaDaFatura.Por conferidoPor;

    @Column(name = "total_centavos")
    private Long totalCentavos;

    @Column(name = "saldo_inicial_centavos")
    private Long saldoInicialCentavos;

    @Column(name = "saldo_final_centavos")
    private Long saldoFinalCentavos;

    @Column(name = "rendimento_fora_centavos", nullable = false)
    private long rendimentoForaCentavos;

    @Column(name = "lido_em", nullable = false)
    private Instant lidoEm;

    protected DocumentoImportadoEntity() {
    }

    DocumentoImportadoEntity(Long ambienteId) {
        this.ambienteId = ambienteId;
    }

    void copiar(DocumentoImportado documento) {
        this.contaId = documento.contaId();
        this.fonte = documento.fonte();
        this.identidade = documento.identidade();
        this.competencia = documento.competencia();
        this.vencimento = documento.vencimento();
        this.perfil = documento.perfil();
        this.de = documento.de();
        this.ate = documento.ate();
        this.conferidoPor = documento.conferidoPor();
        this.totalCentavos = documento.totalCentavos();
        this.saldoInicialCentavos = documento.saldoInicialCentavos();
        this.saldoFinalCentavos = documento.saldoFinalCentavos();
        this.rendimentoForaCentavos = documento.rendimentoForaCentavos();
        this.lidoEm = documento.lidoEm();
    }

    Long id() {
        return id;
    }

    DocumentoImportado paraDominio(List<LinhaImportadaEntity> linhas) {
        return new DocumentoImportado(id, contaId, fonte, identidade, competencia, vencimento,
                perfil, de, ate, conferidoPor, totalCentavos, saldoInicialCentavos,
                saldoFinalCentavos, rendimentoForaCentavos, lidoEm,
                linhas.stream().map(LinhaImportadaEntity::paraDominio).toList());
    }
}
