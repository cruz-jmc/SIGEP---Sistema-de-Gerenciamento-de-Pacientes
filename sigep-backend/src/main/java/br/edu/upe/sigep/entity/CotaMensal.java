package br.edu.upe.sigep.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@jakarta.persistence.EntityListeners(br.edu.upe.sigep.service.impl.AuditoriaOperacional.class)
@Table(name = "cota_mensal")
@NoArgsConstructor
@AllArgsConstructor
@Setter
@Getter
public class CotaMensal {
    private int consumo;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "mes_referencia", columnDefinition = "smallint", nullable = false)
    private Short mesReferencia;
    @Column(name = "ano_referencia", columnDefinition = "smallint", nullable = false)
    private Short anoReferencia;
    @Column(name = "quantidade_cota_limite", nullable = false)
    private Integer qtdCotaLimite;

    @ManyToOne
    @JoinColumn(name = "especialidade_id", nullable = false)
    private Especialidade especialidade;

    @ManyToOne
    @JoinColumn(name = "profissional_id")
    private Profissional profissional;

    @ManyToOne
    @JoinColumn(name = "cadastrado_por", nullable = false)
    private Usuario usuario;

}
