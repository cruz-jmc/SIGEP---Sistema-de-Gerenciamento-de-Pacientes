package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.service.UsuarioAutenticado;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notificacoes")
@RequiredArgsConstructor
public class NotificacaoUsuarioController {

    private final NotificacaoUsuarioService notificacoes;

    @GetMapping
    public List<NotificacaoUsuarioResponseDTO> listar(
            @AuthenticationPrincipal UsuarioAutenticado principal) {
        return notificacoes.listarPorDestinatario(destinatarioId(principal));
    }

    @PatchMapping("/{id}/lida")
    public NotificacaoUsuarioResponseDTO marcarComoLida(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UsuarioAutenticado principal) {
        return notificacoes.marcarComoLida(id, destinatarioId(principal));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/{id}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @AuthenticationPrincipal UsuarioAutenticado principal) {
        notificacoes.excluir(id,destinatarioId(principal));
    }

    private Long destinatarioId(UsuarioAutenticado principal) {
        if (principal == null || principal.id() == null) {
            throw new AccessDeniedException("Não foi possível identificar o usuário autenticado.");
        }
        return principal.id();
    }
}
