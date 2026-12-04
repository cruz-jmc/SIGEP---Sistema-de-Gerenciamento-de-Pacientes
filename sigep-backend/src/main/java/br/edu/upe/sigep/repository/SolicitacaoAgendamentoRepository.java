package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.SolicitacaoAgendamento;
import br.edu.upe.sigep.enums.StatusSolicitacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;

@Repository
public interface SolicitacaoAgendamentoRepository extends JpaRepository<SolicitacaoAgendamento, Long> {

    List<SolicitacaoAgendamento> findByPacienteId(Long pacienteId);

    List<SolicitacaoAgendamento> findByStatusSolicitacao(StatusSolicitacao status);

    @org.springframework.data.jpa.repository.Query("""
            select s from SolicitacaoAgendamento s
            where (:autor is null or s.cadastradoPor.id = :autor)
              and (:paciente is null or s.paciente.id = :paciente)
              and (:status is null or s.statusSolicitacao = :status)
              and (:id is null or s.id = :id)
            order by s.id desc
            """)
    List<SolicitacaoAgendamento> consultar(Long autor, Long paciente, StatusSolicitacao status, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from SolicitacaoAgendamento s where s.id = :id")
    java.util.Optional<SolicitacaoAgendamento> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
}
