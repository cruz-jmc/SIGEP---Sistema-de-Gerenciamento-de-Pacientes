package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.response.PlanoTratamentoResponseDTO;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.enums.StatusTratamento;
import br.edu.upe.sigep.mapper.PlanoTratamentoMapper;
import br.edu.upe.sigep.repository.PlanoTratamentoRepository;
import br.edu.upe.sigep.repository.AgendamentoSessaoRepository;
import br.edu.upe.sigep.enums.StatusPresenca;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('COORDENADOR','FUNCIONARIO')")
@RequiredArgsConstructor
public class PlanoTratamentoService {

    private final FrequenciaPlano frequencia;
    private final br.edu.upe.sigep.service.UsuarioAutenticadoResolver usuario;
    private final PlanoTratamentoRepository planoTratamentoRepository;
    private final PlanoTratamentoMapper mapper;
    private final AgendamentoSessaoRepository agendamentoSessaoRepository;

    @Transactional(readOnly = true)
    public List<PlanoTratamentoResponseDTO> listarTodos() {
        return planoTratamentoRepository.findAll()
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<PlanoTratamentoResponseDTO> buscarPorId(Long id) {
        return planoTratamentoRepository.findById(id)
                .map(mapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public Optional<PlanoTratamentoResponseDTO> buscarPorSolicitacao(Long solicitacaoId) {
        return planoTratamentoRepository.findBySolicitacaoId(solicitacaoId)
                .map(mapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public List<PlanoTratamentoResponseDTO> buscarPorPacienteEStatus(Long pacienteId, StatusTratamento statusPlano) {
        return planoTratamentoRepository.findBySolicitacaoPacienteIdAndStatusPlano(pacienteId, statusPlano)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional
    public PlanoTratamentoResponseDTO cancelarPlano(Long id, String motivo) {
        planoTratamentoRepository.bloquearParaContagemDeComparecimentos(id).orElseThrow(jakarta.persistence.EntityNotFoundException::new);
        var plano=planoTratamentoRepository.findById(id).orElseThrow();
        frequencia.encerrar(plano,StatusTratamento.CANCELADO_MANUAL,motivo,usuario.resolver().getId());
        return mapper.toResponseDTO(plano);
    }
}
