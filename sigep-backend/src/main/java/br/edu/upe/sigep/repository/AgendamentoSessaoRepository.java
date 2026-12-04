package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface AgendamentoSessaoRepository extends JpaRepository<AgendamentoSessao, Long> {
    List<AgendamentoSessao> findByPlanoTratamentoIdOrderByNumeroSessaoAsc(Long planoId);
    long countByPlanoTratamentoIdAndStatusPresenca(Long planoId, StatusPresenca statusPresenca);
    long countByPlanoTratamentoIdAndStatusPresencaAndStatus(
            Long planoId, StatusPresenca statusPresenca, StatusSessao status);

    @Query("select a.planoTratamento.id from AgendamentoSessao a where a.id = :id")
    java.util.Optional<Long> buscarPlanoId(@Param("id") Long id);

    long countByEscalaAtendimentoIdAndDataAgendadaAndCanceladoEmIsNull(Long escalaAtendimentoId, LocalDate dataAgendada);
    boolean existsByPlanoTratamentoIdAndDataAgendadaAndCanceladoEmIsNull(Long planoTratamentoId, LocalDate dataAgendada);
    boolean existsByPlanoTratamentoIdAndNumeroSessaoAndCanceladoEmIsNull(Long planoTratamentoId, Short numeroSessao);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AgendamentoSessao a where a.id = :id")
    java.util.Optional<AgendamentoSessao> findByIdForUpdate(@Param("id") Long id);
    @Query(value="""
            select exists(select from agendamento_sessao a join plano_tratamento p on p.id=a.plano_id
                join escala_atendimento e on e.id=a.escala_atendimento_id where p.paciente_id=:paciente
                and a.data_agendada=:data and e.turno=:turno and a.status='AGENDADA'
                and a.id is distinct from cast(:origem as bigint))
            """,nativeQuery=true)
    boolean conflitoTurno(Long paciente, LocalDate data,String turno,Long origem);
}
