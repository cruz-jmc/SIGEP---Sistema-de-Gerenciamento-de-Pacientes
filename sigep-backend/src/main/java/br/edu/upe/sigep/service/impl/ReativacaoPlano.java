package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.chain.agendamento.*;
import br.edu.upe.sigep.dto.request.AgendamentoSessaoRequestDTO;
import br.edu.upe.sigep.enums.*;
import br.edu.upe.sigep.repository.*;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;

@Service
@RequiredArgsConstructor
public class ReativacaoPlano {
    private final JdbcTemplate jdbc;
    private final PlanoTratamentoRepository planos;
    private final AgendamentoSessaoRepository sessoes;
    private final ValidadorAgendamentoChain regras;
    private final CotaMensalService cotas;
    private final UsuarioAutenticadoResolver usuario;
    private final Clock relogio;

    @Transactional
    @PreAuthorize("hasRole('COORDENADOR')")
    public void reativar(long id,String justificativa) {
        if(justificativa==null || justificativa.isBlank()) throw new IllegalArgumentException("Justifique a reativação.");
        planos.bloquearParaContagemDeComparecimentos(id).orElseThrow(jakarta.persistence.EntityNotFoundException::new);
        var plano=planos.findById(id).orElseThrow();
        if(!List.of(StatusTratamento.CANCELADO_MANUAL,StatusTratamento.CANCELADO_ABSENTEISMO).contains(plano.getStatusPlano()))
            throw new IllegalStateException("Somente planos cancelados podem ser reativados.");
        var pacientes=jdbc.queryForList("select id from paciente where id=? and ativo for update",Long.class,plano.getPacienteId());
        if(pacientes.isEmpty()) throw new IllegalStateException("Paciente inativo.");
        var historico=sessoes.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(id);
        int faltas=0;
        for(var sessao:historico.stream().filter(s->s.getStatus()==StatusSessao.AGENDADA)
                .sorted(java.util.Comparator.comparing(br.edu.upe.sigep.entity.AgendamentoSessao::getDataAgendada)).toList()){
            faltas=sessao.getStatusPresenca()==StatusPresenca.FALTA_NAO_JUSTIFICADA?faltas+1:0;
            if(faltas>=2) throw new IllegalStateException("O histórico ainda contém absenteísmo que impede a reativação.");
        }
        var restaurar=jdbc.queryForList("""
                select a.id from agendamento_sessao a where a.plano_id=? and a.status='CANCELADA'
                and a.status_presenca='PENDENTE' and exists(select from auditoria u where u.tabela_nome='agendamento_sessao'
                and u.registro_id=a.id and u.acao='CANCELAMENTO_PELO_PLANO' and u.criado_em=a.cancelado_em)
                order by a.data_agendada,a.id
                """,Long.class,id);
        if(restaurar.isEmpty()) throw new IllegalStateException("Sem sessões canceladas pelo plano para retomar.");
        plano.setStatusPlano(StatusTratamento.ATIVO);
        Long autor=usuario.resolver().getId();
        for(Long sessaoId:restaurar){
            var s=sessoes.findByIdForUpdate(sessaoId).orElseThrow();
            var escala=s.getEscalaAtendimento();
            if(s.getDataAgendada().atTime(escala.getHoraInicio()).isBefore(LocalDateTime.now(relogio)))
                throw new IllegalStateException("O horário original passou. A reativação exige replanejamento.");
            jdbc.queryForObject("select id from profissional where id=? for update",Long.class,escala.getProfissional().getId());
            jdbc.queryForObject("select id from escala_atendimento where id=? for update",Long.class,escala.getId());
            var vaga=jdbc.queryForList("""
                    select status from data_disponivel_realocacao where agendamento_origem_id=?
                    order by id desc limit 1 for update
                    """,String.class,s.getId());
            if(!vaga.equals(List.of("DISPONIVEL"))) throw new IllegalStateException("A vaga original está indisponível.");
            regras.validar(new ValidacaoAgendamentoContext(new AgendamentoSessaoRequestDTO(id,escala.getId(),s.getNumeroSessao(),s.getDataAgendada()),plano,escala,s));
            cotas.reservar(s,plano.getEspecialidadeId(),s.getDataAgendada());
            s.setStatus(StatusSessao.AGENDADA);
            s.setCanceladoEm(null);
            s.setMotivoCancelamento(null);
            sessoes.flush();
            jdbc.update("update data_disponivel_realocacao set status='CANCELADA' where agendamento_origem_id=? and status='DISPONIVEL'",s.getId());
        }
        jdbc.update("insert into auditoria(tabela_nome,registro_id,acao,usuario_id,justificativa,criado_em) values('plano_tratamento',?,'REATIVACAO',?,?,now())",id,autor,justificativa);
    }
}
