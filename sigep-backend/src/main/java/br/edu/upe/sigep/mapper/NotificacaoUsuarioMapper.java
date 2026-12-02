package br.edu.upe.sigep.mapper;

import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.entity.NotificacaoUsuario;

public final class NotificacaoUsuarioMapper {

    private NotificacaoUsuarioMapper() {
    }

    public static NotificacaoUsuarioResponseDTO toResponse(NotificacaoUsuario notificacao) {
        var plano = notificacao.getPlano();
        return new NotificacaoUsuarioResponseDTO(
                notificacao.getId(),
                notificacao.getTipo(),
                notificacao.getMensagem(),
                notificacao.isLida(),
                notificacao.getCriadaEm(),
                notificacao.getLidoEm(),
                notificacao.getDestinatario().getId(),
                plano == null ? null : plano.getId()
        );
    }
}
