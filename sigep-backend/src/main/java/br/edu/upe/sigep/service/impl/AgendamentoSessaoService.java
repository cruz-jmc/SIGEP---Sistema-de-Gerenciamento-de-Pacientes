package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.chain.agendamento.ValidacaoAgendamentoContext;
import br.edu.upe.sigep.chain.agendamento.ValidadorAgendamentoChain;
import br.edu.upe.sigep.dto.request.AgendamentoSessaoRequestDTO;
import br.edu.upe.sigep.dto.response.AgendamentoSessaoResponseDTO;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;
import br.edu.upe.sigep.event.SessaoConcluidaEvent;
import br.edu.upe.sigep.mapper.AgendamentoSessaoMapper;
import br.edu.upe.sigep.repository.AgendamentoSessaoRepository;
import br.edu.upe.sigep.repository.EscalaAtendimentoRepository;
import br.edu.upe.sigep.repository.PlanoTratamentoRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('COORDENADOR','FUNCIONARIO')")
@RequiredArgsConstructor
public class AgendamentoSessaoService {

    private static final long LIMIAR_ALERTA = 8;

    private final FrequenciaPlano frequencia;
    private final AgendamentoSessaoRepository agendamentoSessaoRepository;
    private final PlanoTratamentoRepository planoTratamentoRepository;
    private final EscalaAtendimentoRepository escalaAtendimentoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AgendamentoSessaoMapper mapper;
    private final ValidadorAgendamentoChain validadorAgendamentoChain;
    private final CotaMensalService cotaMensalService;
    private final DataDisponivelRealocacaoService dataDisponivelRealocacaoService;
    private final ApplicationEventPublisher eventPublisher;
    private final UsuarioAutenticadoResolver usuarioAutenticadoResolver;

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("denyAll()")
    public AgendamentoSessaoResponseDTO salvar(AgendamentoSessaoRequestDTO dto) {
        if (dto.dataAgendada().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("A data agendada não pode estar no passado.");
        }
        var plano = planoTratamentoRepository.findById(dto.planoTratamentoId())
                .orElseThrow(() -> new RuntimeException("Plano de tratamento não encontrado com ID: " + dto.planoTratamentoId()));

        var escala = escalaAtendimentoRepository.findById(dto.escalaAtendimentoId())
                .orElseThrow(() -> new RuntimeException("Escala de atendimento não encontrada com ID: " + dto.escalaAtendimentoId()));

        validadorAgendamentoChain.validar(new ValidacaoAgendamentoContext(dto, plano, escala));

        AgendamentoSessao agendamento = new AgendamentoSessao();
        agendamento.setPlanoTratamento(plano);
        agendamento.setEscalaAtendimento(escala);
        agendamento.setNumeroSessao(dto.numeroSessao());
        agendamento.setDataAgendada(dto.dataAgendada());
        agendamento.setStatus(StatusSessao.AGENDADA);
        agendamento.setStatusPresenca(StatusPresenca.PENDENTE);
        agendamento.setCriadoEm(LocalDateTime.now());

        AgendamentoSessao salvo = agendamentoSessaoRepository.save(agendamento);

        cotaMensalService.reservar(salvo, escala.getEspecialidade().getId(), dto.dataAgendada());

        return mapper.toResponseDTO(salvo);
    }

    @Transactional(readOnly = true)
    public List<AgendamentoSessaoResponseDTO> listarTodos() {
        return agendamentoSessaoRepository.findAll()
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<AgendamentoSessaoResponseDTO> buscarPorId(Long id) {
        return agendamentoSessaoRepository.findById(id)
                .map(mapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public List<AgendamentoSessaoResponseDTO> buscarPorPlanoTratamentoOrdenado(Long planoId) {
        return agendamentoSessaoRepository.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(planoId)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public long contarPorPlanoEStatusPresenca(Long planoId, StatusPresenca status) {
        return agendamentoSessaoRepository.countByPlanoTratamentoIdAndStatusPresenca(planoId, status);
    }

    @Transactional
    public AgendamentoSessaoResponseDTO registrarPresenca(Long id, StatusPresenca status) {
        var usuario = usuarioAutenticadoResolver.resolver();
        AgendamentoSessao agendamento = bloquearPlanoESessao(id)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Agendamento não encontrado com o ID: " + id));

        if (agendamento.getStatus() != StatusSessao.AGENDADA) {
            throw new IllegalStateException("Não é possível registrar presença em sessão cancelada.");
        }
        if (agendamento.getStatusPresenca() != StatusPresenca.PENDENTE) {
            throw new IllegalStateException("A presença desta sessão já foi registrada.");
        }
        if (status == null || status == StatusPresenca.PENDENTE) {
            throw new IllegalArgumentException("Informe um status final de presença.");
        }
        if (agendamento.getPlanoTratamento().getStatusPlano()!=br.edu.upe.sigep.enums.StatusTratamento.ATIVO)
            throw new IllegalStateException("Plano inativo.");
        frequencia.validarHorario(agendamento,status);
        if(status==StatusPresenca.COMPARECEU) agendamento.setStatusPresenca(status);
        else if(status==StatusPresenca.FALTA_PENDENTE_JUSTIFICATIVA || status==StatusPresenca.FALTA_NAO_JUSTIFICADA)
        {
            frequencia.registrarFalta(agendamento);
            frequencia.repor(agendamento,"COMPLEMENTAR",null,usuario.getId());
        }
        else throw new IllegalArgumentException("Registre o atestado físico para justificar a falta.");
        agendamento.setPresencaRegistradaPor(usuario);
        agendamento.setPresencaRegistradaEm(LocalDateTime.now());

        AgendamentoSessao salvo = agendamentoSessaoRepository.save(agendamento);
        Long planoId = salvo.getPlanoTratamento().getId();
        if (status == StatusPresenca.COMPARECEU
                && agendamentoSessaoRepository.countByPlanoTratamentoIdAndStatusPresencaAndStatus(
                        planoId, StatusPresenca.COMPARECEU, StatusSessao.AGENDADA) == LIMIAR_ALERTA) {
            eventPublisher.publishEvent(new SessaoConcluidaEvent(planoId, salvo.getId()));
        }
        if (status==StatusPresenca.COMPARECEU && agendamentoSessaoRepository.countByPlanoTratamentoIdAndStatusPresencaAndStatus(
                planoId,status,StatusSessao.AGENDADA)==10) {
            frequencia.encerrar(salvo.getPlanoTratamento(),br.edu.upe.sigep.enums.StatusTratamento.CONCLUIDO,"Décima presença válida",null);
        }
        if(salvo.getPlanoTratamento().getStatusPlano()==br.edu.upe.sigep.enums.StatusTratamento.ATIVO)
            frequencia.processarPrazo(planoId);
        return mapper.toResponseDTO(salvo);
    }

    @Transactional
    public AgendamentoSessaoResponseDTO cancelarSessao(Long id, String motivo) {
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IllegalArgumentException("O motivo do cancelamento é obrigatório.");
        }

        AgendamentoSessao agendamento = bloquearPlanoESessao(id)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Agendamento não encontrado com o ID: " + id));

        if (agendamento.getStatus() != StatusSessao.AGENDADA) {
            throw new IllegalStateException("A sessão já foi cancelada.");
        }
        if (agendamento.getStatusPresenca()!=StatusPresenca.PENDENTE) throw new IllegalStateException("Sessão com frequência registrada.");
        cotaMensalService.estornar(agendamento);
        agendamento.setStatus(StatusSessao.CANCELADA);
        agendamento.setMotivoCancelamento(motivo);
        agendamento.setCanceladoEm(LocalDateTime.now());

        AgendamentoSessao salva = agendamentoSessaoRepository.save(agendamento);
        dataDisponivelRealocacaoService.disponibilizarVaga(salva);
        frequencia.repor(salva,"SUBSTITUICAO",null,usuarioAutenticadoResolver.resolver().getId());
        return mapper.toResponseDTO(salva);
    }

    private Optional<AgendamentoSessao> bloquearPlanoESessao(Long id) {
        // A leitura escalar evita carregar uma versão da sessão antes dos locks.
        return agendamentoSessaoRepository.buscarPlanoId(id)
                .flatMap(planoTratamentoRepository::bloquearParaContagemDeComparecimentos)
                .flatMap(planoId -> agendamentoSessaoRepository.findByIdForUpdate(id));
    }
    public void atestado(Long id,LocalDate apresentada,String notas,String justificativa,Long autor) {
        frequencia.atestado(id,apresentada,notas,justificativa,autor);
    }
    public void corrigir(Long id,StatusPresenca status,String motivo) {
        frequencia.corrigir(id,status,motivo,usuarioAutenticadoResolver.resolver().getId());
    }
}
