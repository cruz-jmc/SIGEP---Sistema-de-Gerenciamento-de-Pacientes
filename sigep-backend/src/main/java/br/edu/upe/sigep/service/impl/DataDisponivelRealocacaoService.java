package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.request.RealocacaoRequestDTO;
import br.edu.upe.sigep.dto.request.AgendamentoSessaoRequestDTO;
import br.edu.upe.sigep.dto.response.DataDisponivelRealocacaoResponseDTO;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.entity.DataDisponivelRealocacao;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.chain.agendamento.ValidacaoAgendamentoContext;
import br.edu.upe.sigep.chain.agendamento.ValidadorAgendamentoChain;
import br.edu.upe.sigep.enums.CriterioPriorizacaoRealocacao;
import br.edu.upe.sigep.enums.StatusDataDisponivel;
import br.edu.upe.sigep.enums.StatusSessao;
import br.edu.upe.sigep.event.VagaDisponibilizadaEvent;
import br.edu.upe.sigep.mapper.DataDisponivelRealocacaoMapper;
import br.edu.upe.sigep.repository.AgendamentoSessaoRepository;
import br.edu.upe.sigep.repository.DataDisponivelRealocacaoRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.strategy.realocacao.PriorizacaoRealocacaoContext;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DataDisponivelRealocacaoService {

    private final DataDisponivelRealocacaoRepository realocacaoRepository;
    private final AgendamentoSessaoRepository agendamentoSessaoRepository;
    private final UsuarioRepository usuarioRepository;
    private final DataDisponivelRealocacaoMapper mapper;
    private final PriorizacaoRealocacaoContext priorizacaoContext;
    private final CotaMensalService cotaMensalService;
    private final ValidadorAgendamentoChain validadorAgendamentoChain;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public DataDisponivelRealocacaoResponseDTO disponibilizarVaga(Long agendamentoOrigemId) {
        return criarDisponibilidade(agendamentoOrigemId);
    }

    @Transactional
    public DataDisponivelRealocacaoResponseDTO disponibilizarVaga(AgendamentoSessao sessaoCancelada) {
        if (sessaoCancelada == null || sessaoCancelada.getId() == null) {
            throw new IllegalArgumentException("A sessão cancelada deve estar persistida para liberar vaga.");
        }

        return criarDisponibilidade(sessaoCancelada.getId());
    }

    private DataDisponivelRealocacaoResponseDTO criarDisponibilidade(Long agendamentoOrigemId) {
        AgendamentoSessao sessaoCancelada = agendamentoSessaoRepository.findByIdForUpdate(agendamentoOrigemId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Sessão de origem não encontrada com ID: " + agendamentoOrigemId));

        if (sessaoCancelada.getStatus() == StatusSessao.AGENDADA && sessaoCancelada.getCanceladoEm() == null) {
            throw new IllegalStateException("Apenas sessões canceladas podem disponibilizar vaga para realocação.");
        }

        if (realocacaoRepository.existsByAgendamentoOrigemId(sessaoCancelada.getId())) {
            throw new IllegalStateException("Já existe uma disponibilidade registrada para esta sessão de origem.");
        }

        return liberar(sessaoCancelada, obterUsuarioAutenticado().getId());
    }

    public DataDisponivelRealocacaoResponseDTO liberar(AgendamentoSessao sessaoCancelada, Long autor) {
        Usuario usuarioLogado = autor==null ? null : usuarioRepository.getReferenceById(autor);

        DataDisponivelRealocacao disponibilidade = new DataDisponivelRealocacao();
        disponibilidade.setDataDisponivel(sessaoCancelada.getDataAgendada());
        disponibilidade.setStatus(StatusDataDisponivel.DISPONIVEL);
        disponibilidade.setDisponibilizadaEm(LocalDateTime.now());
        disponibilidade.setEscalaAtendimento(sessaoCancelada.getEscalaAtendimento());
        disponibilidade.setPlanoOrigem(sessaoCancelada.getPlanoTratamento());
        disponibilidade.setAgendamentoOrigem(sessaoCancelada);
        disponibilidade.setCadastradoPor(usuarioLogado);

        DataDisponivelRealocacao salva = realocacaoRepository.save(disponibilidade);
        if (!salva.getDataDisponivel().isBefore(LocalDate.now())) {
            eventPublisher.publishEvent(new VagaDisponibilizadaEvent(
                    salva.getId(), salva.getEscalaAtendimento().getId(), salva.getDataDisponivel()));
        }
        return mapper.toResponseDTO(salva);
    }

    @Transactional(readOnly = true)
    public List<DataDisponivelRealocacaoResponseDTO> listarDisponiveis() {
        return listarDisponiveis(CriterioPriorizacaoRealocacao.DATA_MAIS_PROXIMA);
    }

    @Transactional(readOnly = true)
    public List<DataDisponivelRealocacaoResponseDTO> listarDisponiveis(CriterioPriorizacaoRealocacao criterio) {
        List<DataDisponivelRealocacao> vagas = realocacaoRepository.findByStatus(StatusDataDisponivel.DISPONIVEL);
        return priorizacaoContext.executarPriorizacao(criterio, vagas.stream().filter(v -> !v.getDataDisponivel().isBefore(LocalDate.now())).toList())
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<DataDisponivelRealocacaoResponseDTO> sugerirMelhorVaga(CriterioPriorizacaoRealocacao criterio) {
        return listarDisponiveis(criterio).stream().findFirst();
    }

    @Transactional(readOnly=true)
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('FUNCIONARIO','COORDENADOR')")
    public List<java.util.Map<String,Object>> elegiveis(long id) {
        if(!realocacaoRepository.existsById(id)) throw new EntityNotFoundException("Vaga inexistente.");
        return jdbc.queryForList("""
                select a.id,pa.nome_completo as "pacienteNome",a.data_agendada as "dataAgendada",a.numero_sessao as "numeroSessao"
                from data_disponivel_realocacao v join escala_atendimento e on e.id=v.escala_atendimento_id
                join profissional pr on pr.id=e.profissional_id and pr.ativo join especialidade esp on esp.id=e.especialidade_id and esp.ativo
                join plano_tratamento pt on pt.especialidade_id=e.especialidade_id and pt.grupo=e.grupo and pt.status_plano='ATIVO'
                join paciente pa on pa.id=pt.paciente_id and pa.ativo join agendamento_sessao a on a.plano_id=pt.id
                join escala_atendimento anterior on anterior.id=a.escala_atendimento_id and anterior.turno=e.turno
                join cota_mensal c on c.especialidade_id=e.especialidade_id and c.ano_referencia=extract(year from v.data_disponivel)
                and c.mes_referencia=extract(month from v.data_disponivel)
                where v.id=? and v.status='DISPONIVEL' and e.ativo and a.status='AGENDADA' and a.status_presenca='PENDENTE'
                and v.data_disponivel+e.hora_inicio>=(now() at time zone 'America/Recife')
                and a.data_agendada>v.data_disponivel and v.data_disponivel between e.vigencia_inicio and e.vigencia_fim
                and (a.cota_reservada_id=c.id or c.consumo<c.quantidade_cota_limite)
                and (select count(*) from agendamento_sessao x where x.escala_atendimento_id=e.id and x.data_agendada=v.data_disponivel and x.status='AGENDADA')<e.pacientes_por_turno
                and not exists(select from agendamento_sessao x join plano_tratamento t on t.id=x.plano_id
                  join escala_atendimento y on y.id=x.escala_atendimento_id where t.paciente_id=pt.paciente_id
                  and x.status='AGENDADA' and x.data_agendada=v.data_disponivel and y.turno=e.turno)
                order by a.data_agendada,pa.nome_completo,a.id
                """,id);
    }

    @Transactional
    public DataDisponivelRealocacaoResponseDTO realocar(Long realocacaoId, RealocacaoRequestDTO dto) {
        // Trava a sessão antes de uma disponibilidade que a exclusão da sessão pode referenciar.
        var destino = agendamentoSessaoRepository.findByIdForUpdate(dto.getAgendamentoDestinoId());
        DataDisponivelRealocacao disponibilidade = realocacaoRepository.buscarPorIdComLock(realocacaoId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Disponibilidade de realocação não encontrada com ID: " + realocacaoId));

        if (disponibilidade.getStatus() != StatusDataDisponivel.DISPONIVEL) {
            throw new IllegalStateException(
                    "Esta vaga não está disponível para realocação (status atual: " + disponibilidade.getStatus() + ").");
        }

        AgendamentoSessao agendamentoDestino = destino
                .orElseThrow(() -> new EntityNotFoundException(
                        "Agendamento de destino não encontrado com ID: " + dto.getAgendamentoDestinoId()));

        if (disponibilidade.getAgendamentoOrigem() != null
                && disponibilidade.getAgendamentoOrigem().getId().equals(agendamentoDestino.getId())) {
            throw new IllegalArgumentException("O agendamento de destino não pode ser o mesmo da origem.");
        }

        if (agendamentoDestino.getStatus() != StatusSessao.AGENDADA) {
            throw new IllegalStateException("Apenas sessões com status AGENDADA podem ser realocadas.");
        }
        if (disponibilidade.getDataDisponivel().isBefore(LocalDate.now())) {
            throw new IllegalStateException("A data disponibilizada para realocação já está no passado.");
        }

        var escala = disponibilidade.getEscalaAtendimento();
        var anterior = agendamentoDestino.getEscalaAtendimento();
        if(escala.getHoraInicio()!=null && disponibilidade.getDataDisponivel().atTime(escala.getHoraInicio())
                .isBefore(LocalDateTime.now(java.time.ZoneId.of("America/Recife"))))
            throw new IllegalStateException("O turno disponível já começou.");
        if(agendamentoDestino.getStatusPresenca()!=br.edu.upe.sigep.enums.StatusPresenca.PENDENTE ||
                !disponibilidade.getDataDisponivel().isBefore(agendamentoDestino.getDataAgendada()) ||
                escala.getGrupo()!=agendamentoDestino.getPlanoTratamento().getGrupo() ||
                !escala.getTurno().equals(anterior.getTurno()) ||
                !escala.getEspecialidade().getId().equals(anterior.getEspecialidade().getId()))
            throw new IllegalStateException("A vaga precisa antecipar uma sessão pendente compatível.");
        var planoId=agendamentoDestino.getPlanoTratamento().getId();
        String statusAtual=jdbc.queryForObject("select status_plano from plano_tratamento where id=? for no key update",String.class,planoId);
        if(!"ATIVO".equals(statusAtual)) throw new IllegalStateException("Plano inativo.");
        jdbc.queryForObject("select id from paciente where id=? for update",Long.class,agendamentoDestino.getPlanoTratamento().getPacienteId());
        jdbc.queryForList("select id from profissional where id in (?,?) order by id for update",Long.class,
                anterior.getProfissional().getId(),escala.getProfissional().getId());
        jdbc.queryForObject("select id from escala_atendimento where id=? for update",Long.class,escala.getId());
        AgendamentoSessaoRequestDTO validacao = new AgendamentoSessaoRequestDTO(
                agendamentoDestino.getPlanoTratamento().getId(),
                disponibilidade.getEscalaAtendimento().getId(),
                agendamentoDestino.getNumeroSessao(),
                disponibilidade.getDataDisponivel());
        validadorAgendamentoChain.validar(new ValidacaoAgendamentoContext(
                validacao, agendamentoDestino.getPlanoTratamento(), disponibilidade.getEscalaAtendimento(),agendamentoDestino));

        cotaMensalService.reservar(agendamentoDestino,
                disponibilidade.getEscalaAtendimento().getEspecialidade().getId(),
                disponibilidade.getDataDisponivel());

        DataDisponivelRealocacao liberada = new DataDisponivelRealocacao();
        liberada.setDataDisponivel(agendamentoDestino.getDataAgendada());
        liberada.setEscalaAtendimento(agendamentoDestino.getEscalaAtendimento());
        liberada.setPlanoOrigem(agendamentoDestino.getPlanoTratamento());
        liberada.setStatus(StatusDataDisponivel.DISPONIVEL);
        liberada.setDisponibilizadaEm(LocalDateTime.now());
        liberada.setCadastradoPor(obterUsuarioAutenticado());
        realocacaoRepository.save(liberada);
        eventPublisher.publishEvent(new VagaDisponibilizadaEvent(liberada.getId(),liberada.getEscalaAtendimento().getId(),liberada.getDataDisponivel()));
        agendamentoDestino.setEscalaAtendimento(disponibilidade.getEscalaAtendimento());
        agendamentoDestino.setDataAgendada(disponibilidade.getDataDisponivel());
        agendamentoSessaoRepository.save(agendamentoDestino);

        disponibilidade.setAgendamentoDestino(agendamentoDestino);
        disponibilidade.setStatus(StatusDataDisponivel.REALOCADA);
        disponibilidade.setRealocadaEm(LocalDateTime.now());

        var plano = agendamentoDestino.getPlanoTratamento();
        eventPublisher.publishEvent(new br.edu.upe.sigep.event.MovimentoClinico(
                br.edu.upe.sigep.enums.TipoNotificacao.REALOCACAO_EFETUADA,disponibilidade.getId(),
                plano.getSolicitacao().getCadastradoPor().getId(),plano.getId(),"Sessão realocada para " + disponibilidade.getDataDisponivel()));
        return mapper.toResponseDTO(realocacaoRepository.save(disponibilidade));
    }

    private Usuario obterUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new IllegalStateException("Usuário não autenticado.");
        }
        return usuarioRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Usuário autenticado não encontrado: " + auth.getName()));
    }
}
