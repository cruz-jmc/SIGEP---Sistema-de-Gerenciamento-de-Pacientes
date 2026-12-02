package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.request.SolicitacaoAgendamentoRequestDTO;
import br.edu.upe.sigep.dto.response.SolicitacaoAgendamentoResponseDTO;
import br.edu.upe.sigep.entity.*;
import br.edu.upe.sigep.enums.StatusSolicitacao;
import br.edu.upe.sigep.enums.StatusTratamento;
import br.edu.upe.sigep.enums.StatusSessao;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.DiaSemana;
import br.edu.upe.sigep.factory.PlanoTratamentoFactory;
import br.edu.upe.sigep.chain.agendamento.ValidacaoAgendamentoContext;
import br.edu.upe.sigep.chain.agendamento.ValidadorAgendamentoChain;
import br.edu.upe.sigep.dto.request.AgendamentoSessaoRequestDTO;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import br.edu.upe.sigep.mapper.SolicitacaoAgendamentoMapper;
import br.edu.upe.sigep.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SolicitacaoAgendamentoService {

    private final SolicitacaoAgendamentoRepository solicitacaoAgendamentoRepository;
    private final PlanoTratamentoRepository planoTratamentoRepository;
    private final PacienteRepository pacienteRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final ProfissionalRepository profissionalRepository;
    private final UsuarioRepository usuarioRepository;
    private final EscalaAtendimentoRepository escalaAtendimentoRepository;
    private final AgendamentoSessaoRepository agendamentoSessaoRepository;
    private final CotaMensalService cotaMensalService;
    private final SolicitacaoAgendamentoMapper mapper;
    private final PlanoTratamentoFactory planoTratamentoFactory;
    private final ValidadorAgendamentoChain validadorAgendamentoChain;
    private final UsuarioAutenticadoResolver usuarioAutenticadoResolver;

    @Transactional
    public SolicitacaoAgendamentoResponseDTO salvar(SolicitacaoAgendamentoRequestDTO dto) {
        Paciente paciente = pacienteRepository.findById(dto.getPacienteId())
                .orElseThrow(() -> new IllegalArgumentException("Paciente não encontrado com ID: " + dto.getPacienteId()));

        Especialidade especialidade = especialidadeRepository.findById(dto.getEspecialidadeId())
                .orElseThrow(() -> new IllegalArgumentException("Especialidade não encontrada com ID: " + dto.getEspecialidadeId()));

        Usuario cadastradoPor = usuarioAutenticadoResolver.resolver();

        Profissional profissional = null;
        if (dto.getProfissionalId() != null) {
            profissional = profissionalRepository.findById(dto.getProfissionalId())
                    .orElseThrow(() -> new IllegalArgumentException("Profissional não encontrado com ID: " + dto.getProfissionalId()));
        }

        SolicitacaoAgendamento solicitacao = mapper.toEntity(dto, paciente, especialidade, profissional, cadastradoPor);
        solicitacao.setCriadoEm(LocalDateTime.now());
        solicitacao.setStatusSolicitacao(StatusSolicitacao.PENDENTE);

        SolicitacaoAgendamento salva = solicitacaoAgendamentoRepository.save(solicitacao);
        return mapper.toResponseDTO(salva);
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> listarTodas() {
        return solicitacaoAgendamentoRepository.findAll()
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SolicitacaoAgendamentoResponseDTO> buscarPorId(Long id) {
        return solicitacaoAgendamentoRepository.findById(id)
                .map(mapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> buscarPorPaciente(Long pacienteId) {
        return solicitacaoAgendamentoRepository.findByPacienteId(pacienteId)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> buscarPorStatus(StatusSolicitacao status) {
        return solicitacaoAgendamentoRepository.findByStatusSolicitacao(status)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> listarPendentes() {
        return solicitacaoAgendamentoRepository.findByStatusSolicitacao(StatusSolicitacao.PENDENTE)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional
    public SolicitacaoAgendamentoResponseDTO aprovarSolicitacao(Long id) {
        Usuario revisor = usuarioAutenticadoResolver.resolver();
        SolicitacaoAgendamento solicitacao = solicitacaoAgendamentoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Solicitação não encontrada com ID: " + id));

        if (solicitacao.getStatusSolicitacao() != StatusSolicitacao.PENDENTE) {
            throw new IllegalArgumentException("Esta solicitação já foi analisada anteriormente.");
        }

        LocalDateTime agora = LocalDateTime.now();
        solicitacao.setAnalisadoPor(revisor);
        solicitacao.setRevisadoEm(agora);
        solicitacao.setStatusSolicitacao(StatusSolicitacao.APROVADA);
        SolicitacaoAgendamento salva = solicitacaoAgendamentoRepository.save(solicitacao);

        PlanoTratamento plano = planoTratamentoRepository.save(
                planoTratamentoFactory.criar(salva, revisor, agora));
        gerarSessoes(plano, salva);

        return mapper.toResponseDTO(salva);
    }

    private void gerarSessoes(PlanoTratamento plano, SolicitacaoAgendamento solicitacao) {
        List<EscalaAtendimento> escalasBase = solicitacao.getProfissional() == null
                ? escalaAtendimentoRepository.findByAtivoTrueAndGrupoAndEspecialidadeId(
                        solicitacao.getGrupo(), solicitacao.getEspecialidade().getId())
                : escalaAtendimentoRepository.findByProfissionalIdAndAtivoTrue(
                        solicitacao.getProfissional().getId()).stream()
                        .filter(e -> e.getGrupo() == solicitacao.getGrupo()
                                && e.getEspecialidade().getId().equals(solicitacao.getEspecialidade().getId()))
                        .toList();
        List<EscalaAtendimento> escalas = selecionarProfissionalElegivel(escalasBase, solicitacao);

        LocalDate data = solicitacao.getDataAtendimentoInicial().isBefore(LocalDate.now())
                ? LocalDate.now() : solicitacao.getDataAtendimentoInicial();
        LocalDate limite = escalas.stream().map(EscalaAtendimento::getVigenciaFim)
                .max(LocalDate::compareTo).orElse(data);
        for (short numero = 1; numero <= 10; numero++) {
            EscalaAtendimento escala = encontrarEscala(escalas, data);
            while (escala == null && !data.isAfter(limite)) {
                data = data.plusDays(1);
                escala = encontrarEscala(escalas, data);
            }
            if (escala == null) throw new IllegalStateException("Não há disponibilidade de escala para completar as dez sessões.");
            AgendamentoSessaoRequestDTO dto = new AgendamentoSessaoRequestDTO(
                    plano.getId(), escala.getId(), numero, data);
            validadorAgendamentoChain.validar(new ValidacaoAgendamentoContext(dto, plano, escala));
            cotaMensalService.decrementarCota(escala.getProfissional().getId(), escala.getEspecialidade().getId(), data);
            AgendamentoSessao sessao = new AgendamentoSessao();
            sessao.setPlanoTratamento(plano);
            sessao.setEscalaAtendimento(escala);
            sessao.setNumeroSessao(numero);
            sessao.setDataAgendada(data);
            sessao.setStatus(StatusSessao.AGENDADA);
            sessao.setStatusPresenca(StatusPresenca.PENDENTE);
            sessao.setCriadoEm(LocalDateTime.now());
            agendamentoSessaoRepository.save(sessao);
            data = data.plusDays(1);
        }
    }

    private List<EscalaAtendimento> selecionarProfissionalElegivel(
            List<EscalaAtendimento> escalasBase, SolicitacaoAgendamento solicitacao) {
        var elegiveis = escalasBase.stream()
                .filter(e -> e.isAtivo() && e.getProfissional() != null && e.getProfissional().isAtivo()
                        && e.getEspecialidade() != null && e.getEspecialidade().isAtivo())
                .sorted(java.util.Comparator.comparing(e -> e.getProfissional().getId()))
                .collect(java.util.stream.Collectors.groupingBy(
                        e -> e.getProfissional().getId(), java.util.LinkedHashMap::new,
                        java.util.stream.Collectors.toList()));
        for (List<EscalaAtendimento> candidato : elegiveis.values()) {
            candidato.sort(java.util.Comparator.comparing(EscalaAtendimento::getId));
            if (consegueGerarDez(candidato, solicitacao.getDataAtendimentoInicial())) return candidato;
        }
        throw new IllegalStateException("Nenhum profissional elegível consegue atender as dez sessões.");
    }

    private boolean consegueGerarDez(List<EscalaAtendimento> escalas, LocalDate dataInicial) {
        LocalDate data = dataInicial.isBefore(LocalDate.now()) ? LocalDate.now() : dataInicial;
        LocalDate limite = escalas.stream().map(EscalaAtendimento::getVigenciaFim)
                .max(LocalDate::compareTo).orElse(data);
        for (short numero = 1; numero <= 10; numero++) {
            EscalaAtendimento escala = encontrarEscala(escalas, data);
            while (escala == null && !data.isAfter(limite)) {
                data = data.plusDays(1);
                escala = encontrarEscala(escalas, data);
            }
            if (escala == null
                    || agendamentoSessaoRepository.countByEscalaAtendimentoIdAndDataAgendadaAndCanceladoEmIsNull(
                    escala.getId(), data) >= escala.getPacientesPorTurno()
                    || !cotaMensalService.temCotaDisponivel(
                    escala.getProfissional().getId(), escala.getEspecialidade().getId(), data)) return false;
            data = data.plusDays(1);
        }
        return true;
    }

    private EscalaAtendimento encontrarEscala(List<EscalaAtendimento> escalas, java.time.LocalDate data) {
        return escalas.stream().filter(e -> e.getDiaSemana() == DiaSemana.fromLocalDate(data)
                && !data.isBefore(e.getVigenciaInicio()) && !data.isAfter(e.getVigenciaFim())).findFirst().orElse(null);
    }

    @Transactional
    public SolicitacaoAgendamentoResponseDTO rejeitarSolicitacao(Long id, String motivo) {
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IllegalArgumentException("O motivo da rejeição é obrigatório.");
        }
        Usuario revisor = usuarioAutenticadoResolver.resolver();

        SolicitacaoAgendamento solicitacao = solicitacaoAgendamentoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Solicitação não encontrada com ID: " + id));

        if (solicitacao.getStatusSolicitacao() != StatusSolicitacao.PENDENTE) {
            throw new IllegalArgumentException("Esta solicitação já foi analisada anteriormente.");
        }

        solicitacao.setAnalisadoPor(revisor);
        solicitacao.setMotivoRejeicao(motivo);
        solicitacao.setRevisadoEm(LocalDateTime.now());
        solicitacao.setStatusSolicitacao(StatusSolicitacao.REJEITADA);
        return mapper.toResponseDTO(solicitacaoAgendamentoRepository.save(solicitacao));
    }
}
