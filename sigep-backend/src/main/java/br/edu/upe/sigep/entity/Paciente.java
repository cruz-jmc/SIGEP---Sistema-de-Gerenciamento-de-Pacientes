package br.edu.upe.sigep.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;


@Entity
@jakarta.persistence.EntityListeners(br.edu.upe.sigep.service.impl.AuditoriaOperacional.class)
@Table(name = "paciente")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class Paciente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "nome_completo", length = 200, nullable = false)
    private String nomeCompleto;
    @Column(length = 11, nullable = false, unique = true)
    private String cpf;
    @Column(name = "data_nascimento", nullable = false)
    private LocalDate dataNascimento;
    @Column(name = "cartao_sus", length = 15, nullable = false, unique = true)
    private String cartaoSus;
    @Column(length = 20, nullable = false)
    private String telefone;
    @Column(length = 300, nullable = false)
    private String endereco;
    @Column(name = "ubs_origem",length = 200, nullable = false)
    private String ubsOrigem;
    @Column(nullable = false)
    private boolean ativo = true;
    @ManyToOne
    @JoinColumn(name = "cadastrado_por")
    private Usuario cadastradoPor;
    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;
}
