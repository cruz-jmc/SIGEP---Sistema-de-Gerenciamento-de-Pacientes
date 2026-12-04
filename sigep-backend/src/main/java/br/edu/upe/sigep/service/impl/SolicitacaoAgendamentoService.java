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
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('COORDENADOR','FUNCIONARIO')")
@RequiredArgsConstructor
public class SolicitacaoAgendamentoService {

    private final SolicitacaoAgendamentoRepository solicitacaoAgendamentoRepository;
    private final PlanoTratamentoRepository planoTratamentoRepository;
    private final PacienteRepository pacienteRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final ProfissionalRepository profissionalRepository;
    private final org.springframework.context.ApplicationEventPublisher eventos;
    private final PreviaAgendamento previsao;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final EscalaAtendimentoRepository escalaAtendimentoRepository;
    private final AgendamentoSessaoRepository agendamentoSessaoRepository;
    private final CotaMensalService cotaMensalService;
    private final SolicitacaoAgendamentoMapper mapper;
    private final PlanoTratamentoFactory planoTratamentoFactory;
    private final ValidadorAgendamentoChain validadorAgendamentoChain;
    private final UsuarioAutenticadoResolver usuarioAutenticadoResolver;

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('FUNCIONARIO')")
    @Transactional
    public SolicitacaoAgendamentoResponseDTO salvar(SolicitacaoAgendamentoRequestDTO dto) {
        var solicitacao = preparar(dto);
        solicitacao.setCriadoEm(LocalDateTime.now());
        solicitacao.setStatusSolicitacao(StatusSolicitacao.PENDENTE);

        SolicitacaoAgendamento salva = solicitacaoAgendamentoRepository.save(solicitacao);
        publicar(salva, br.edu.upe.sigep.enums.TipoNotificacao.SOLICITACAO_CRIADA, salva.getId());
        return mapper.toResponseDTO(salva);
    }

    private SolicitacaoAgendamento preparar(SolicitacaoAgendamentoRequestDTO dto) {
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

        if (!paciente.isAtivo() || !especialidade.isAtivo() || (profissional != null &&
                (!profissional.isAtivo() || !profissional.getEspecialidade().getId().equals(especialidade.getId())))) {
            throw new IllegalStateException("Cadastro inativo ou profissional incompatível.");
        }
        return mapper.toEntity(dto, paciente, especialidade, profissional, cadastradoPor);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('FUNCIONARIO')")
    public SolicitacaoAgendamentoResponseDTO reenviar(Long id, SolicitacaoAgendamentoRequestDTO dto) {
        var s = solicitacaoAgendamentoRepository.findByIdForUpdate(id).orElseThrow(jakarta.persistence.EntityNotFoundException::new);
        if (!s.getCadastradoPor().getId().equals(autorDaConsulta())) throw new jakarta.persistence.EntityNotFoundException("Solicitação inexistente.");
        if (s.getStatusSolicitacao() != StatusSolicitacao.REJEITADA) throw new IllegalStateException("Reenvio requer solicitação reprovada.");
        var nova = preparar(dto);
        s.setPaciente(nova.getPaciente());
        s.setEspecialidade(nova.getEspecialidade());
        s.setProfissional(nova.getProfissional());
        s.setEncaminhadoEm(nova.getEncaminhadoEm());
        s.setTurno(nova.getTurno());
        s.setDataAtendimentoInicial(nova.getDataAtendimentoInicial());
        s.setAnalisadoPor(null);
        s.setMotivoRejeicao(null);
        s.setRevisadoEm(null);
        s.setStatusSolicitacao(StatusSolicitacao.PENDENTE);
        var ultimaDecisao = jdbc.queryForObject("select max(id) from decisao_solicitacao where solicitacao_id=?",Long.class,id);
        publicar(s, br.edu.upe.sigep.enums.TipoNotificacao.SOLICITACAO_REENVIADA, ultimaDecisao);
        return mapper.toResponseDTO(s);
    }

    @Transactional(readOnly=true)
    public List<java.util.Map<String,Object>> decisoes(long id) {
        if(solicitacaoAgendamentoRepository.consultar(autorDaConsulta(),null,null,id).isEmpty())
            throw new jakarta.persistence.EntityNotFoundException("Solicitação inexistente.");
        return jdbc.queryForList("""
                select d.id,d.resultado,d.registrado_em,d.justificativa,u.nome revisor from decisao_solicitacao d
                join usuario u on u.id=d.revisor_id where d.solicitacao_id=? order by d.id
                """,id);
    }

    private Long autorDaConsulta() {
        Usuario usuario = usuarioAutenticadoResolver.resolver();
        return usuario.getPerfil() == br.edu.upe.sigep.enums.PerfilUsuario.COORDENADOR ? null : usuario.getId();
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> listarTodas() {
        return solicitacaoAgendamentoRepository.consultar(autorDaConsulta(), null, null, null)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SolicitacaoAgendamentoResponseDTO> buscarPorId(Long id) {
        return solicitacaoAgendamentoRepository.consultar(autorDaConsulta(), null, null, id).stream().findFirst()
                .map(mapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> buscarPorPaciente(Long pacienteId) {
        return solicitacaoAgendamentoRepository.consultar(autorDaConsulta(), pacienteId, null, null)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> buscarPorStatus(StatusSolicitacao status) {
        return solicitacaoAgendamentoRepository.consultar(autorDaConsulta(), null, status, null)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional(readOnly = true)
    public List<SolicitacaoAgendamentoResponseDTO> listarPendentes() {
        return solicitacaoAgendamentoRepository.findByStatusSolicitacao(StatusSolicitacao.PENDENTE)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional
    public SolicitacaoAgendamentoResponseDTO aprovarSolicitacao(Long id, Confirmacao confirmacao) {
        Usuario revisor = usuarioAutenticadoResolver.resolver();
        SolicitacaoAgendamento solicitacao = solicitacaoAgendamentoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Solicitação não encontrada com ID: " + id));

        if (solicitacao.getStatusSolicitacao() != StatusSolicitacao.PENDENTE) {
            throw new IllegalArgumentException("Esta solicitação já foi analisada anteriormente.");
        }

        jdbc.queryForObject("select id from paciente where id=? and ativo for update", Long.class, solicitacao.getPaciente().getId());
        if (!solicitacao.getEspecialidade().isAtivo() || solicitacao.getEspecialidade().getLimiteComplementares()==null)
            throw new IllegalStateException("Especialidade inativa ou limite de complementares ausente.");
        var previa = calcular(solicitacao, confirmacao);
        if (previa.profissionalId()==null) throw new IllegalStateException("Sem profissional elegível.");
        profissionalRepository.bloquear(previa.profissionalId()).orElseThrow();
        previa = previsao.calcular(solicitacao, previa.profissionalId(), previa.datas().stream().map(PreviaAgendamento.DataPrevista::data).toList());
        if (previa.datas().stream().anyMatch(d -> d.conflito()!=null)) throw new IllegalStateException("A prévia possui conflitos.");
        if(confirmacao!=null && ((confirmacao.grupoConfirmado()!=null && confirmacao.grupoConfirmado()!=previa.grupo()) ||
                (confirmacao.escalasConfirmadas()!=null && !confirmacao.escalasConfirmadas().equals(
                        previa.datas().stream().map(PreviaAgendamento.DataPrevista::escalaId).toList()))))
            throw new IllegalStateException("A disponibilidade mudou. Consulte uma nova prévia.");
        solicitacao.setGrupo(previa.grupo());
        solicitacao.setProfissional(profissionalRepository.getReferenceById(previa.profissionalId()));
        LocalDateTime agora = LocalDateTime.now();
        solicitacao.setAnalisadoPor(revisor);
        solicitacao.setRevisadoEm(agora);
        solicitacao.setStatusSolicitacao(StatusSolicitacao.APROVADA);
        SolicitacaoAgendamento salva = solicitacaoAgendamentoRepository.save(solicitacao);

        var plano = planoTratamentoFactory.criar(salva, revisor, agora);
        plano.setGrupo(previa.grupo());
        plano.setPacienteId(salva.getPaciente().getId());
        plano.setEspecialidadeId(salva.getEspecialidade().getId());
        plano.setLimiteComplementares(salva.getEspecialidade().getLimiteComplementares());
        planoTratamentoRepository.save(plano);
        registrarDecisao(salva, confirmacao == null ? null : confirmacao.justificativa());
        short numero=0;
        for (var dia : previa.datas()) {
            numero++;
            LocalDate data=dia.data();
            var escala=escalaAtendimentoRepository.getReferenceById(dia.escalaId());
            AgendamentoSessaoRequestDTO dto = new AgendamentoSessaoRequestDTO(
                    plano.getId(), escala.getId(), numero, data);
            validadorAgendamentoChain.validar(new ValidacaoAgendamentoContext(dto, plano, escala));
            AgendamentoSessao sessao = new AgendamentoSessao();
            sessao.setPlanoTratamento(plano);
            sessao.setEscalaAtendimento(escala);
            sessao.setNumeroSessao(numero);
            sessao.setDataAgendada(data);
            sessao.setStatus(StatusSessao.AGENDADA);
            sessao.setStatusPresenca(StatusPresenca.PENDENTE);
            sessao.setCriadoEm(LocalDateTime.now());
            cotaMensalService.reservar(sessao, escala.getEspecialidade().getId(), data);
            agendamentoSessaoRepository.save(sessao);
        }
        return mapper.toResponseDTO(salva);
    }

    public record Confirmacao(Long profissionalId,List<LocalDate> datas,String justificativa,br.edu.upe.sigep.enums.Grupos grupoConfirmado,List<Long> escalasConfirmadas) {}

    @Transactional(readOnly=true)
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    public PreviaAgendamento.Resultado previa(Long id, Confirmacao c) {
        return calcular(solicitacaoAgendamentoRepository.findById(id).orElseThrow(jakarta.persistence.EntityNotFoundException::new), c);
    }

    private PreviaAgendamento.Resultado calcular(SolicitacaoAgendamento s, Confirmacao c) {
        var padrao = PreviaAgendamento.datasPadrao(s.getDataAtendimentoInicial());
        var datas = c == null || c.datas()==null ? padrao : c.datas();
        if (datas.size()!=10 || datas.stream().anyMatch(java.util.Objects::isNull) || !datas.stream().distinct().sorted().toList().equals(datas))
            throw new IllegalArgumentException("Informe dez datas distintas em ordem.");
        if (!datas.equals(padrao) && (c.justificativa()==null || c.justificativa().isBlank()))
            throw new IllegalArgumentException("Justifique as exceções de data.");
        Long profissional = c!=null && c.profissionalId()!=null ? c.profissionalId() :
                (s.getProfissional()==null ? null : s.getProfissional().getId());
        return previsao.calcular(s,profissional,datas);
    }

    private void registrarDecisao(SolicitacaoAgendamento s,String justificativa) {
        var decisao = jdbc.queryForObject("insert into decisao_solicitacao(solicitacao_id,revisor_id,resultado,registrado_em,justificativa) values (?,?,?,now(),?) returning id", Long.class,
                s.getId(),s.getAnalisadoPor().getId(),s.getStatusSolicitacao().name(),justificativa);
        publicar(s, s.getStatusSolicitacao()==StatusSolicitacao.APROVADA ?
                br.edu.upe.sigep.enums.TipoNotificacao.SOLICITACAO_APROVADA :
                br.edu.upe.sigep.enums.TipoNotificacao.SOLICITACAO_REJEITADA, decisao);
    }

    private void publicar(SolicitacaoAgendamento s, br.edu.upe.sigep.enums.TipoNotificacao tipo, Long chave) {
        eventos.publishEvent(new br.edu.upe.sigep.event.MovimentoClinico(tipo,chave,s.getCadastradoPor().getId(),null,
                "Solicitação " + s.getId() + " • " + s.getStatusSolicitacao().name()));
        jdbc.update("insert into auditoria(tabela_nome,registro_id,acao,usuario_id,criado_em) values('solicitacao_agendamento',?,?,?,now())",
                s.getId(),tipo.name(),usuarioAutenticadoResolver.resolver().getId());
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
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
        registrarDecisao(solicitacao,motivo);
        return mapper.toResponseDTO(solicitacaoAgendamentoRepository.save(solicitacao));
    }
}
