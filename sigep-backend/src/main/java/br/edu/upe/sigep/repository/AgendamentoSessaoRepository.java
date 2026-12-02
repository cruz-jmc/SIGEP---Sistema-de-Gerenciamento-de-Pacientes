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
}
