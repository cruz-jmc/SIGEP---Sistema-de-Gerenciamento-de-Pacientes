package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.enums.*;
import br.edu.upe.sigep.repository.*;
import java.time.*;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FrequenciaPlano {
    private final Clock relogio;
    private final JdbcTemplate jdbc;
    private final CotaMensalService cotas;
    private final AgendamentoSessaoRepository sessoes;
    private final PlanoTratamentoRepository planos;
    private final EscalaAtendimentoRepository escalas;
    private final CotaMensalRepository competencias;
    private final org.springframework.context.ApplicationEventPublisher eventos;
    private final DataDisponivelRealocacaoService vagas;

    public void validarHorario(AgendamentoSessao s, StatusPresenca status) {
        var inicio = s.getDataAgendada().atTime(s.getEscalaAtendimento().getHoraInicio());
        var fim = s.getDataAgendada().atTime(s.getEscalaAtendimento().getHoraFim());
        var agora = LocalDateTime.now(relogio);
        if (status == StatusPresenca.COMPARECEU ? agora.isBefore(inicio) : !agora.isAfter(fim))
            throw new IllegalStateException("Registro antecipado para o turno.");
    }

    public void registrarFalta(AgendamentoSessao s) {
        cotas.estornar(s);
        LocalDate proxima = jdbc.queryForObject("""
                select min(data_agendada) from agendamento_sessao where plano_id=? and data_agendada>?
                and status='AGENDADA'
                """, LocalDate.class,s.getPlanoTratamento().getId(),s.getDataAgendada());
        LocalDate dia = proxima==null ? s.getDataAgendada().plusDays(15) : proxima;
        s.setPrazoAtestado(dia.plusDays(1).atStartOfDay(relogio.getZone()).toInstant());
        s.setStatusPresenca(StatusPresenca.FALTA_PENDENTE_JUSTIFICATIVA);
    }

    public void repor(AgendamentoSessao origem,String natureza,LocalDate escolhida,Long autor) {
        var plano=origem.getPlanoTratamento();
        if(plano.getStatusPlano()!=StatusTratamento.ATIVO) return;
        var historico=sessoes.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(plano.getId());
        if(historico.stream().anyMatch(s -> origem.getId().equals(s.getSessaoOrigemId()) && s.getStatus()==StatusSessao.AGENDADA)) return;
        if(natureza.equals("COMPLEMENTAR") && historico.stream().filter(s -> s.getNatureza().equals(natureza) &&
                s.getStatus()==StatusSessao.AGENDADA).count()>=plano.getLimiteComplementares()) {
            return;
        }
        LocalDate data=escolhida!=null ? escolhida : historico.stream().map(AgendamentoSessao::getDataAgendada)
                .max(LocalDate::compareTo).orElseThrow().plusDays(15);
        jdbc.queryForObject("select id from paciente where id=? for update",Long.class,plano.getPacienteId());
        jdbc.queryForList("select id from profissional where especialidade_id=? and ativo order by id for update",Long.class,plano.getEspecialidadeId());
        var opcoes=jdbc.queryForList("""
                select e.id from escala_atendimento e join profissional p on p.id=e.profissional_id
                where p.ativo and e.ativo and e.especialidade_id=? and e.grupo=? and e.turno=?
                and e.dia_semana=extract(dow from ?::date) and ? between e.vigencia_inicio and e.vigencia_fim
                order by e.id for update of e
                """,Long.class,plano.getEspecialidadeId(),plano.getGrupo().name(),origem.getEscalaAtendimento().getTurno(),data,data);
        boolean choque=jdbc.queryForObject("""
                select exists(select from agendamento_sessao a join escala_atendimento e on e.id=a.escala_atendimento_id
                join plano_tratamento p on p.id=a.plano_id where p.paciente_id=? and a.data_agendada=? and e.turno=?
                and a.status='AGENDADA')
                """,Boolean.class,plano.getPacienteId(),data,origem.getEscalaAtendimento().getTurno());
        var escala=opcoes.stream().map(escalas::getReferenceById).filter(e ->
                sessoes.countByEscalaAtendimentoIdAndDataAgendadaAndCanceladoEmIsNull(e.getId(),data)<e.getPacientesPorTurno())
                .findFirst();
        var cota=competencias.bloquearCompetencia(plano.getEspecialidadeId(),(short)data.getMonthValue(),(short)data.getYear());
        if(choque || escala.isEmpty() || data.isBefore(LocalDate.now(relogio)) || cota.isEmpty() ||
                cota.get().getConsumo()>=cota.get().getQtdCotaLimite()) {
            pendencia(origem,natureza,"Sem escala, capacidade ou cota compatível na data.");
            return;
        }
        var nova=new AgendamentoSessao();
        nova.setPlanoTratamento(plano);
        nova.setEscalaAtendimento(escala.get());
        nova.setNumeroSessao((short)(historico.stream().mapToInt(AgendamentoSessao::getNumeroSessao).max().orElse(0)+1));
        nova.setDataAgendada(data);
        nova.setStatus(StatusSessao.AGENDADA);
        nova.setStatusPresenca(StatusPresenca.PENDENTE);
        nova.setCriadoEm(LocalDateTime.now(relogio));
        nova.setNatureza(natureza);
        nova.setSessaoOrigemId(origem.getId());
        cotas.reservar(nova,plano.getEspecialidadeId(),data);
        sessoes.save(nova);
        resolver(origem,natureza,autor);
    }

    private void pendencia(AgendamentoSessao origem,String tipo,String motivo) {
        var inseridas = jdbc.queryForList("""
                insert into pendencia_tratamento(sessao_id,tipo,motivo,criada_em) values(?,?,?,now())
                on conflict(sessao_id,tipo) where resolvida_em is null do nothing returning id
                """,Long.class,origem.getId(),tipo,motivo);
        if (!inseridas.isEmpty() && "COMPLEMENTAR".equals(tipo))
            eventos.publishEvent(new br.edu.upe.sigep.event.MovimentoClinico(
                    br.edu.upe.sigep.enums.TipoNotificacao.PENDENCIA_COMPLEMENTAR,inseridas.get(0),null,
                    origem.getPlanoTratamento().getId(),"Complementar pendente para a sessão " + origem.getId()));
    }
    @Transactional(readOnly=true)
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    public List<java.util.Map<String,Object>> pendencias() {
        return jdbc.queryForList("""
                select p.id,p.sessao_id,a.plano_id,p.tipo,p.motivo,p.criada_em
                from pendencia_tratamento p join agendamento_sessao a on a.id=p.sessao_id
                where p.resolvida_em is null order by p.criada_em,p.id
                """);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    public void resolverPendencia(long id,LocalDate data,String justificativa,Long autor) {
        if(justificativa==null || justificativa.isBlank()) throw new IllegalArgumentException("Informe a justificativa.");
        var origens=jdbc.queryForList("select sessao_id from pendencia_tratamento where id=?",Long.class,id);
        if(origens.isEmpty()) throw new jakarta.persistence.EntityNotFoundException("Pendência inexistente.");
        var sessao=bloquear(origens.getFirst());
        var tipos=jdbc.queryForList("select tipo from pendencia_tratamento where id=? and resolvida_em is null for update",String.class,id);
        if(tipos.isEmpty()) throw new IllegalStateException("Pendência já resolvida.");
        String tipo=tipos.getFirst();
        if(tipo.equals("CORRECAO_PRESENCA")) corrigir(sessao.getId(),StatusPresenca.COMPARECEU,justificativa,autor);
        else {
            if(data==null) throw new IllegalArgumentException("Informe a data da reposição.");
            repor(sessao,tipo,data,autor);
        }
        if(Boolean.TRUE.equals(jdbc.queryForObject("select resolvida_em is null from pendencia_tratamento where id=?",Boolean.class,id)))
            throw new IllegalStateException("A pendência continua sem disponibilidade.");
        auditar("pendencia_tratamento",id,"RESOLUCAO",justificativa,autor);
    }

    private void resolver(AgendamentoSessao s,String tipo,Long autor) {
        jdbc.update("update pendencia_tratamento set resolvida_em=now(),resolvida_por=? where sessao_id=? and tipo=? and resolvida_em is null",
                autor,s.getId(),tipo);
    }

    @Transactional
    public void corrigir(Long id,StatusPresenca status,String motivo,Long autor) {
        var s=bloquear(id);
        if(motivo==null || motivo.isBlank() || s.getStatus()!=StatusSessao.AGENDADA || s.getStatusPresenca()==StatusPresenca.PENDENTE)
            throw new IllegalArgumentException("Correção exige registro anterior e justificativa.");
        if(status!=StatusPresenca.COMPARECEU && status!=StatusPresenca.FALTA_NAO_JUSTIFICADA)
            throw new IllegalArgumentException("Use o registro de atestado para abonar falta.");
        validarHorario(s,status);
        var anterior=s.getStatusPresenca();
        if(anterior==status) return;
        var plano=s.getPlanoTratamento();
        if(status==StatusPresenca.COMPARECEU) {
            var c=competencias.bloquearCompetencia(plano.getEspecialidadeId(),(short)s.getDataAgendada().getMonthValue(),(short)s.getDataAgendada().getYear());
            if(s.getCotaReservadaId()==null && (c.isEmpty() || c.get().getConsumo()>=c.get().getQtdCotaLimite())) {
                pendencia(s,"CORRECAO_PRESENCA",motivo);
                auditar("agendamento_sessao",id,"PENDENCIA_CORRECAO",motivo,autor);
                return;
            }
            cotas.reservar(s,plano.getEspecialidadeId(),s.getDataAgendada());
            s.setStatusPresenca(status);
            resolver(s,"CORRECAO_PRESENCA",autor);
            resolver(s,"COMPLEMENTAR",autor);
            for (var extra:sessoes.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(plano.getId())) {
                if(id.equals(extra.getSessaoOrigemId()) && extra.getNatureza().equals("COMPLEMENTAR") &&
                        extra.getStatus()==StatusSessao.AGENDADA && extra.getStatusPresenca()==StatusPresenca.PENDENTE &&
                        !extra.getDataAgendada().isBefore(LocalDate.now(relogio))) cancelar(extra,motivo,autor);
            }
        } else {
            if(anterior!=StatusPresenca.COMPARECEU) throw new IllegalStateException("A falta já foi registrada.");
            registrarFalta(s);
            repor(s,"COMPLEMENTAR",null,autor);
        }
        s.setPresencaRegistradaPor(jdbcUsuario(autor));
        s.setPresencaRegistradaEm(LocalDateTime.now(relogio));
        sessoes.flush();
        long total=sessoes.countByPlanoTratamentoIdAndStatusPresencaAndStatus(plano.getId(),StatusPresenca.COMPARECEU,StatusSessao.AGENDADA);
        if(total<8) {
            jdbc.update("delete from notificacao_usuario where tipo_notificacao='ALERTA_OITAVA_SESSAO' and plano_id=?",plano.getId());
            jdbc.update("delete from ocorrencia_notificacao where tipo_notificacao='ALERTA_OITAVA_SESSAO' and chave_ocorrencia=?",plano.getId());
        } else if(total==8 && status==StatusPresenca.COMPARECEU)
            eventos.publishEvent(new br.edu.upe.sigep.event.SessaoConcluidaEvent(plano.getId(),id));
        if(total<10 && plano.getStatusPlano()==StatusTratamento.CONCLUIDO) {
            plano.setStatusPlano(StatusTratamento.ENCERRADO_INCOMPLETO);
            jdbc.update("delete from notificacao_usuario where plano_id=? and tipo_notificacao='CONCLUIDO'",plano.getId());
            jdbc.update("delete from ocorrencia_notificacao where chave_ocorrencia=? and tipo_notificacao='CONCLUIDO'",plano.getId());
            eventos.publishEvent(new br.edu.upe.sigep.event.MovimentoClinico(TipoNotificacao.ENCERRADO_INCOMPLETO,
                    plano.getId(),null,plano.getId(),"Plano encerrado incompleto após correção da frequência."));
            auditar("plano_tratamento",plano.getId(),"ENCERRADO_INCOMPLETO",motivo,autor);
        }
        if(total==10 && plano.getStatusPlano()==StatusTratamento.ATIVO) encerrar(plano,StatusTratamento.CONCLUIDO,motivo,autor);
        auditar("agendamento_sessao",id,"CORRECAO_PRESENCA",motivo,autor);
        processarPrazo(plano.getId());
    }

    private final UsuarioRepository usuarios;
    private br.edu.upe.sigep.entity.Usuario jdbcUsuario(Long id) { return usuarios.getReferenceById(id); }

    private void cancelar(AgendamentoSessao s,String motivo,Long autor) {
        cotas.estornar(s);
        s.setStatus(StatusSessao.CANCELADA);
        s.setCanceladoEm(LocalDateTime.now(relogio));
        s.setMotivoCancelamento(motivo);
        if(!s.getDataAgendada().isBefore(LocalDate.now(relogio))) vagas.liberar(s,autor);
    }

    @Transactional
    public void atestado(Long id, LocalDate apresentada, String notas, String justificativa, Long autor) {
        var s = bloquear(id);
        var hoje = LocalDate.now(relogio);
        if (s.getPrazoAtestado()==null || (s.getStatusPresenca()!=StatusPresenca.FALTA_PENDENTE_JUSTIFICATIVA && s.getStatusPresenca()!=StatusPresenca.FALTA_NAO_JUSTIFICADA) ||
                apresentada==null || apresentada.isBefore(s.getDataAgendada()) || apresentada.isAfter(hoje) ||
                !apresentada.atStartOfDay(relogio.getZone()).toInstant().isBefore(s.getPrazoAtestado()))
            throw new IllegalArgumentException("Data de apresentação fora do prazo ou sessão sem falta.");
        if (!relogio.instant().isBefore(s.getPrazoAtestado()) && (justificativa==null || justificativa.isBlank()))
            throw new IllegalArgumentException("Justifique o registro tardio.");
        jdbc.update("""
                insert into atestado(sessao_id,apresentado_em,registrado_em,registrado_por,notas_administrativas,justificativa_registro_tardio)
                values (?,?,now(),?,?,?)
                """,id,apresentada,autor,notas,justificativa);
        s.setStatusPresenca(StatusPresenca.FALTA_JUSTIFICADA_POR_ATESTADO);
        auditar("agendamento_sessao", id, "REGISTRO_ATESTADO", justificativa, autor);
        processarPrazo(s.getPlanoTratamento().getId());
    }

    public AgendamentoSessao bloquear(Long id) {
        var plano = sessoes.buscarPlanoId(id).orElseThrow(jakarta.persistence.EntityNotFoundException::new);
        planos.bloquearParaContagemDeComparecimentos(plano).orElseThrow();
        return sessoes.findByIdForUpdate(id).orElseThrow();
    }

    @Transactional
    public void processarPrazo(Long planoId) {
        planos.bloquearParaContagemDeComparecimentos(planoId).orElseThrow();
        var plano=planos.findById(planoId).orElseThrow();
        var historico=sessoes.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(planoId);
        int sequencia=0;
        boolean cancelar=false;
        for(var s : historico.stream().sorted(java.util.Comparator.comparing(AgendamentoSessao::getDataAgendada)
                .thenComparing(AgendamentoSessao::getId)).toList()) {
            if(s.getStatus()!=StatusSessao.AGENDADA) continue;
            if(s.getStatusPresenca()==StatusPresenca.FALTA_PENDENTE_JUSTIFICATIVA &&
                    s.getPrazoAtestado()!=null && !relogio.instant().isBefore(s.getPrazoAtestado())) {
                s.setStatusPresenca(StatusPresenca.FALTA_NAO_JUSTIFICADA);
                auditar("agendamento_sessao",s.getId(),"EXPIRACAO_ATESTADO",null,null);
            }
            sequencia=s.getStatusPresenca()==StatusPresenca.FALTA_NAO_JUSTIFICADA ? sequencia+1 : 0;
            if(sequencia>=2) cancelar=true;
        }
        if(!cancelar && plano.getStatusPlano()==StatusTratamento.ATIVO &&
                historico.stream().noneMatch(s -> s.getStatus()==StatusSessao.AGENDADA && (s.getStatusPresenca()==StatusPresenca.PENDENTE ||
                    s.getStatusPresenca()==StatusPresenca.FALTA_PENDENTE_JUSTIFICATIVA)) &&
                historico.stream().filter(s -> "COMPLEMENTAR".equals(s.getNatureza()) && s.getStatus()==StatusSessao.AGENDADA).count()>=plano.getLimiteComplementares())
            encerrar(plano,StatusTratamento.ENCERRADO_INCOMPLETO,"Limite de complementares esgotado",null);
        if(cancelar && plano.getStatusPlano()==StatusTratamento.ATIVO)
            encerrar(plano,StatusTratamento.CANCELADO_ABSENTEISMO,"Duas faltas injustificadas consecutivas",null);
    }

    public void encerrar(PlanoTratamento plano, StatusTratamento status, String motivo, Long autor) {
        if(motivo==null || motivo.isBlank()) throw new IllegalArgumentException("Justificativa obrigatória.");
        if(plano.getStatusPlano()!=StatusTratamento.ATIVO) throw new IllegalStateException("Plano inativo.");
        plano.setStatusPlano(status);
        for(var s:sessoes.findByPlanoTratamentoIdOrderByNumeroSessaoAsc(plano.getId())) {
            if(s.getStatus()!=StatusSessao.AGENDADA || s.getStatusPresenca()!=StatusPresenca.PENDENTE) continue;
            cancelar(s,motivo,autor);
            jdbc.update("""
                    insert into auditoria(tabela_nome,registro_id,acao,usuario_id,ator,justificativa,criado_em)
                    values('agendamento_sessao',?,'CANCELAMENTO_PELO_PLANO',?,?,?,?)
                    """,s.getId(),autor,autor==null?"SISTEMA":"USUARIO",motivo,s.getCanceladoEm());
        }
        eventos.publishEvent(new br.edu.upe.sigep.event.MovimentoClinico(
                br.edu.upe.sigep.enums.TipoNotificacao.valueOf(status.name()),plano.getId(),null,plano.getId(),
                "Plano " + plano.getId() + " • " + status.name()));
        auditar("plano_tratamento",plano.getId(),status.name(),motivo,autor);
    }

    private void auditar(String tabela,Long id,String acao,String motivo,Long autor) {
        jdbc.update("insert into auditoria(tabela_nome,registro_id,acao,justificativa,ator,usuario_id,criado_em) values(?,?,?,?,?,?,localtimestamp)",
                tabela,id,acao,motivo,autor==null?"SISTEMA":"USUARIO",autor);
    }
}
