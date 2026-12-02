package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.enums.StatusTratamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlanoTratamentoRepository extends JpaRepository<PlanoTratamento, Long> {

    Optional<PlanoTratamento> findBySolicitacaoId(Long solicitacaoId);
    List<PlanoTratamento> findBySolicitacaoPacienteIdAndStatusPlano(Long pacienteId, StatusTratamento statusPlano);

    // Serializa alterações da contagem sem bloquear verificações de FK para o plano.
    @Query(value = "select id from plano_tratamento where id = :id for no key update", nativeQuery = true)
    Optional<Long> bloquearParaContagemDeComparecimentos(@Param("id") Long id);
}
