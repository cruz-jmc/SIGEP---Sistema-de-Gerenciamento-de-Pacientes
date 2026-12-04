package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.Especialidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EspecialidadeRepository extends JpaRepository<Especialidade, Long> {
    Optional<Especialidade> findByNome(String nome);
    boolean existsByNome(String nome);
    boolean existsByNomeAndIdNot(String nome, Long id);
    List<Especialidade> findByAtivoTrue();
    @org.springframework.data.jpa.repository.Query(value = """
            select exists(select from profissional where especialidade_id=:id and ativo)
                or exists(select from escala_atendimento where especialidade_id=:id and ativo)
                or exists(select from plano_tratamento where especialidade_id=:id and status_plano='ATIVO')
                or exists(select from solicitacao_agendamento where especialidade_id=:id and status_solicitacao='PENDENTE')
            """, nativeQuery=true)
    boolean temVinculoAtivo(Long id);
}
