package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.Profissional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProfissionalRepository extends JpaRepository<Profissional, Long> {
    Optional<Profissional> findByRegistroConselho(String registroConselho);
    boolean existsByConselhoAndRegistroConselho(String conselho, String registroConselho);
    boolean existsByConselhoAndRegistroConselhoAndIdNot(String conselho, String registroConselho, Long id);
    @org.springframework.data.jpa.repository.Query(value = """
            select exists(select from escala_atendimento where profissional_id=:id and (not :somenteAtivos or ativo))
              or exists(select from solicitacao_agendamento where profissional_solicitado_id=:id
                        and (not :somenteAtivos or status_solicitacao='PENDENTE'))
              or exists(select from agendamento_sessao a join escala_atendimento e on e.id=a.escala_atendimento_id
                        where e.profissional_id=:id and a.status='AGENDADA' and a.status_presenca='PENDENTE')
            """, nativeQuery=true)
    boolean temVinculos(Long id, boolean somenteAtivos);

    List<Profissional> findByAtivoTrue();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Profissional p where p.id=:id")
    Optional<Profissional> bloquear(Long id);
}
