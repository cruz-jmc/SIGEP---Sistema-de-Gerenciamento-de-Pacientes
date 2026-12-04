package br.edu.upe.sigep.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> usuarioAtual(
            Authentication authentication) {

        var principal=(br.edu.upe.sigep.service.UsuarioAutenticado)authentication.getPrincipal();
        return ResponseEntity.ok(
                Map.of(
                        "id", principal.id(),
                        "nome", principal.nome()==null?"":principal.nome(),
                        "email", authentication.getName(),
                        "autenticado", authentication.isAuthenticated(),
                        "permissoes", authentication.getAuthorities()
                                .stream()
                                .map(autoridade -> autoridade.getAuthority())
                                .toList()
                )
        );
    }
}