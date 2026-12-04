package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.enums.StatusSolicitacao;
import br.edu.upe.sigep.service.impl.RelatoriosService;
import br.edu.upe.sigep.service.impl.RelatoriosService.Filtro;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/relatorios")
@RequiredArgsConstructor
public class RelatoriosController {
    private final RelatoriosService relatorios;

    @GetMapping("/agenda")
    public List<Map<String,Object>> agenda(@ModelAttribute Filtro filtro) { return relatorios.agenda(filtro); }

    @GetMapping("/frequencia")
    public RelatoriosService.Frequencia frequencia(@ModelAttribute Filtro filtro) { return relatorios.frequencia(filtro); }

    @GetMapping("/cotas")
    public List<Map<String,Object>> cotas(@ModelAttribute Filtro filtro) { return relatorios.cotas(filtro); }

    @GetMapping("/solicitacoes")
    public Map<String,Object> solicitacoes(@ModelAttribute Filtro filtro,@RequestParam(required=false) Long funcionario,
                                          @RequestParam(required=false) StatusSolicitacao situacao) {
        return relatorios.solicitacoes(filtro,funcionario,situacao);
    }
}
