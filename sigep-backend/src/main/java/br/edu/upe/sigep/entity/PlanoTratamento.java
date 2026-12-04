package br.edu.upe.sigep.entity;

import br.edu.upe.sigep.enums.StatusTratamento;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@jakarta.persistence.EntityListeners(br.edu.upe.sigep.service.impl.AuditoriaOperacional.class)
@Table(name = "plano_tratamento")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class PlanoTratamento {
    @Enumerated(EnumType.STRING)
    private br.edu.upe.sigep.enums.Grupos grupo;
    private Long pacienteId;
    private Long especialidadeId;
    private Integer limiteComplementares;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private StatusTratamento statusPlano;

    @Column(name = "aprovado_em")
    private LocalDateTime aprovadoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @OneToOne
    @JoinColumn(name = "solicitacao_id", nullable = false, unique = true)
    private SolicitacaoAgendamento solicitacao;

    @ManyToOne
    @JoinColumn(name = "aprovado_por", nullable = false)
    private Usuario aprovadoPor;
}