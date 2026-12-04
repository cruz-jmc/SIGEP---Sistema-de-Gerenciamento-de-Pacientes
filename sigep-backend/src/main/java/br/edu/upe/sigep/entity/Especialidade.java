package br.edu.upe.sigep.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@jakarta.persistence.EntityListeners(br.edu.upe.sigep.service.impl.AuditoriaOperacional.class)
@Table(name = "especialidade" )
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class Especialidade {
    private Integer limiteComplementares;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 150, nullable = false, unique = true)
    private String nome;
    @Column(nullable = false)
    private String descricao;
    @Column(nullable = false)
    private boolean ativo =true;
}
