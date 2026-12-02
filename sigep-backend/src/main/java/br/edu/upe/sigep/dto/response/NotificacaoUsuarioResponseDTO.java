package br.edu.upe.sigep.dto.response;

import br.edu.upe.sigep.enums.TipoNotificacao;

import java.time.LocalDateTime;

public record NotificacaoUsuarioResponseDTO(
        Long id,
        TipoNotificacao tipo,
        String mensagem,
        boolean lida,
        LocalDateTime criadaEm,
        LocalDateTime lidoEm,
        Long destinatarioId,
        Long planoId
) {
}
