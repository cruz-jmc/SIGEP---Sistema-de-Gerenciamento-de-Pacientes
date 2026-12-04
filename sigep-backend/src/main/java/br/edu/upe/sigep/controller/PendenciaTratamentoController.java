package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.service.impl.FrequenciaPlano;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/pendencias")
@RequiredArgsConstructor
public class PendenciaTratamentoController {
    private final FrequenciaPlano frequencia;
    private final UsuarioAutenticadoResolver usuario;
    public record Resolucao(LocalDate data, String justificativa) {}

    @GetMapping
    public List<Map<String,Object>> abertas() {
        return frequencia.pendencias();
    }

    @PostMapping("/{id}/resolver")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resolver(@PathVariable long id, @RequestBody Resolucao resolucao) {
        frequencia.resolverPendencia(id,resolucao.data(),resolucao.justificativa(),usuario.resolver().getId());
    }
}
