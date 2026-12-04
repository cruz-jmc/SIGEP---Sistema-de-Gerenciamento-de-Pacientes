package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.CotaMensal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CotaMensalRepository extends JpaRepository<CotaMensal, Long> {

    Optional<CotaMensal> findByEspecialidadeIdAndMesReferenciaAndAnoReferencia(Long especialidade, short mes, short ano);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CotaMensal c where c.especialidade.id=:especialidade and c.mesReferencia=:mes and c.anoReferencia=:ano")
    Optional<CotaMensal> bloquearCompetencia(Long especialidade, short mes, short ano);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CotaMensal c where c.id=:id")
    Optional<CotaMensal> bloquear(Long id);

    @Query("""
           SELECT c FROM CotaMensal c
           WHERE (:profissionalId IS NULL OR EXISTS (SELECT p.id FROM Profissional p WHERE p.id=:profissionalId AND p.especialidade=c.especialidade))
             AND (:especialidadeId IS NULL OR c.especialidade.id = :especialidadeId)
             AND (:mes IS NULL OR c.mesReferencia = :mes)
             AND (:ano IS NULL OR c.anoReferencia = :ano)
           """)
    List<CotaMensal> consultarPorFiltros(
            @Param("profissionalId") Long profissionalId,
            @Param("especialidadeId") Long especialidadeId,
            @Param("mes") Short mes,
            @Param("ano") Short ano);
}