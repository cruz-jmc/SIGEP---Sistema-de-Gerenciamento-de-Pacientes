package br.edu.upe.sigep.repository;

import br.edu.upe.sigep.entity.NotificacaoUsuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface NotificacaoUsuarioRepository extends JpaRepository<NotificacaoUsuario, Long> {
    @Modifying
    @Query("delete from NotificacaoUsuario n where n.id=:id and n.destinatario.id=:destinatario")
    int excluirPropria(@Param("id") Long id, @Param("destinatario") Long destinatario);

    @Modifying
    @Query(value = """
            insert into ocorrencia_notificacao (tipo_notificacao, chave_ocorrencia)
            values (:tipo, :chave)
            on conflict (tipo_notificacao, chave_ocorrencia) do nothing
            """, nativeQuery = true)
    int registrarOcorrencia(@Param("tipo") String tipo, @Param("chave") Long chave);

    List<NotificacaoUsuario> findByDestinatarioIdOrderByCriadaEmDescIdDesc(Long destinatarioId);

    List<NotificacaoUsuario> findByDestinatarioIdAndLidaFalse(Long destinatarioId);

    Optional<NotificacaoUsuario> findByIdAndDestinatarioId(Long id, Long destinatarioId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update NotificacaoUsuario n
               set n.lida = true, n.lidoEm = :lidoEm
             where n.id = :id
               and n.destinatario.id = :destinatarioId
               and n.lida = false
            """)
    int marcarComoLidaSeNaoLida(@Param("id") Long id,
                              @Param("destinatarioId") Long destinatarioId,
                              @Param("lidoEm") LocalDateTime lidoEm);
}
