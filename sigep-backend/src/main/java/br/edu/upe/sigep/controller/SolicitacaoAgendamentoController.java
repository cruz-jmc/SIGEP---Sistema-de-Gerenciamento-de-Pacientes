package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.dto.request.SolicitacaoAgendamentoRequestDTO;
import br.edu.upe.sigep.dto.response.SolicitacaoAgendamentoResponseDTO;
import br.edu.upe.sigep.enums.StatusSolicitacao;
import br.edu.upe.sigep.service.impl.SolicitacaoAgendamentoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/solicitacoes")
@RequiredArgsConstructor
public class SolicitacaoAgendamentoController {

    private final SolicitacaoAgendamentoService solicitacaoService;

    @PostMapping
    public ResponseEntity<SolicitacaoAgendamentoResponseDTO> criar(
            @Valid @RequestBody SolicitacaoAgendamentoRequestDTO dto) {
        SolicitacaoAgendamentoResponseDTO criada = solicitacaoService.salvar(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(criada);
    }

    @GetMapping
    public ResponseEntity<List<SolicitacaoAgendamentoResponseDTO>> listarTodas() {
        return ResponseEntity.ok(solicitacaoService.listarTodas());
    }

    @GetMapping("/pendentes")
    public ResponseEntity<List<SolicitacaoAgendamentoResponseDTO>> listarPendentes() {
        return ResponseEntity.ok(solicitacaoService.listarPendentes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SolicitacaoAgendamentoResponseDTO> buscarPorId(
            @PathVariable Long id) {
        return solicitacaoService.buscarPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/paciente/{pacienteId}")
    public ResponseEntity<List<SolicitacaoAgendamentoResponseDTO>> buscarPorPaciente(
            @PathVariable Long pacienteId) {
        return ResponseEntity.ok(
                solicitacaoService.buscarPorPaciente(pacienteId));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<SolicitacaoAgendamentoResponseDTO>> buscarPorStatus(
            @PathVariable StatusSolicitacao status) {
        return ResponseEntity.ok(
                solicitacaoService.buscarPorStatus(status));
    }

    @GetMapping("/{id}/decisoes")
    public List<java.util.Map<String,Object>> decisoes(@PathVariable long id) {
        return solicitacaoService.decisoes(id);
    }

    @PutMapping("/{id}/reenviar")
    public SolicitacaoAgendamentoResponseDTO reenviar(@PathVariable Long id, @Valid @RequestBody SolicitacaoAgendamentoRequestDTO dto) {
        return solicitacaoService.reenviar(id,dto);
    }

    @PostMapping("/{id}/previa")
    public br.edu.upe.sigep.service.impl.PreviaAgendamento.Resultado previa(@PathVariable Long id,
            @RequestBody(required=false) SolicitacaoAgendamentoService.Confirmacao opcoes) {
        return solicitacaoService.previa(id,opcoes);
    }

    @PatchMapping("/{id}/aprovar")
    public ResponseEntity<SolicitacaoAgendamentoResponseDTO> aprovar(
            @PathVariable Long id, @RequestBody(required=false) SolicitacaoAgendamentoService.Confirmacao opcoes) {
        return ResponseEntity.ok(
                solicitacaoService.aprovarSolicitacao(id,opcoes));
    }

    @PatchMapping("/{id}/rejeitar")
    public ResponseEntity<SolicitacaoAgendamentoResponseDTO> rejeitar(
            @PathVariable Long id,
            @RequestBody String motivo) {
        return ResponseEntity.ok(
                solicitacaoService.rejeitarSolicitacao(id, motivo));
    }
}
