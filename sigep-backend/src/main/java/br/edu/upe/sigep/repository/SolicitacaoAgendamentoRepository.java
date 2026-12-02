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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from SolicitacaoAgendamento s where s.id = :id")
    java.util.Optional<SolicitacaoAgendamento> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
}
