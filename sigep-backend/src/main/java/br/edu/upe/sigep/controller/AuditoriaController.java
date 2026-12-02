package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.dto.response.AuditoriaResponseDTO;
import br.edu.upe.sigep.mapper.AuditoriaMapper;
import br.edu.upe.sigep.service.impl.AuditoriaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auditorias")
@RequiredArgsConstructor
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    @GetMapping("/usuario/{usuarioId}")
    public ResponseEntity<List<AuditoriaResponseDTO>>
    listarPorUsuario(@PathVariable Long usuarioId) {

        return ResponseEntity.ok(
                auditoriaService.listarPorUsuario(usuarioId)
                        .stream()
                        .map(AuditoriaMapper::toResponse)
                        .toList()
        );
    }

    @GetMapping("/tabela/{tabelaNome}")
    public ResponseEntity<List<AuditoriaResponseDTO>>
    listarPorTabela(@PathVariable String tabelaNome) {

        return ResponseEntity.ok(
                auditoriaService.listarPorTabela(tabelaNome)
                        .stream()
                        .map(AuditoriaMapper::toResponse)
                        .toList()
        );
    }

    @GetMapping("/registro/{registroId}")
    public ResponseEntity<List<AuditoriaResponseDTO>>
    listarPorRegistro(@PathVariable Long registroId) {

        return ResponseEntity.ok(
                auditoriaService.listarPorRegistro(registroId)
                        .stream()
                        .map(AuditoriaMapper::toResponse)
                        .toList()
        );
    }

    @GetMapping("/cronologica")
    public ResponseEntity<List<AuditoriaResponseDTO>>
    listarCronologicamente() {

        return ResponseEntity.ok(
                auditoriaService.listarCronologicamente()
                        .stream()
                        .map(AuditoriaMapper::toResponse)
                        .toList()
        );
    }
}