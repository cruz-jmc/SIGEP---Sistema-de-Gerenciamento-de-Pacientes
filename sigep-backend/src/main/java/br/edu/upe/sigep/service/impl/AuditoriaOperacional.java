package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.*;
import br.edu.upe.sigep.service.UsuarioAutenticado;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PreUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import java.util.LinkedHashMap;
import java.util.Map;

/** Usa a conexão da transação JPA e inclui somente os atributos administrativos enumerados. */
@Component
@RequiredArgsConstructor
public class AuditoriaOperacional {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private record Estado(String tabela, Long id, Map<String,Object> atributos) {}

    @PostPersist public void criado(Object registro) { gravar(registro,false); }
    @PreUpdate public void alterado(Object registro) { gravar(registro,true); }

    private void gravar(Object registro,boolean alteracao) {
        Estado estado=estado(registro);
        var auth=SecurityContextHolder.getContext().getAuthentication();
        Long idUsuario=null;
        if(auth!=null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())){
            idUsuario=auth.getPrincipal() instanceof UsuarioAutenticado principal ? principal.id() :
                    jdbc.queryForObject("select id from usuario where email=?",Long.class,auth.getName());
        }
        String posterior=json.writeValueAsString(estado.atributos());
        String anterior=null;
        if(alteracao){
            // O nome da tabela vem exclusivamente dos tipos tratados abaixo.
            anterior=jdbc.queryForObject("select (select jsonb_object_agg(key,value) from jsonb_each(to_jsonb(t)) where ?::jsonb ?? key)::text from "
                    +estado.tabela()+" t where id=?",String.class,posterior,estado.id());
        }
        jdbc.update("""
                insert into auditoria(tabela_nome,registro_id,acao,dados_anteriores,dados_novos,usuario_id,ator,criado_em)
                values(?,?,?,cast(? as jsonb),cast(? as jsonb),?,?,localtimestamp)
                """,estado.tabela(),estado.id(),alteracao?"ATUALIZACAO":"CADASTRO",anterior,posterior,idUsuario,idUsuario==null?"SISTEMA":"USUARIO");
    }

    private Estado estado(Object registro) {
        return switch (registro) {
            case Paciente p -> new Estado("paciente",p.getId(),Map.of("ativo",p.isAtivo()));
            case Profissional p -> new Estado("profissional",p.getId(),Map.of("ativo",p.isAtivo(),"especialidade_id",p.getEspecialidade().getId()));
            case Especialidade e -> {
                Map<String,Object> valores=new LinkedHashMap<>();
                valores.put("ativo",e.isAtivo()); valores.put("limite_complementares",e.getLimiteComplementares());
                yield new Estado("especialidade",e.getId(),valores);
            }
            case EscalaAtendimento e -> new Estado("escala_atendimento",e.getId(),
                    Map.of("turno",e.getTurno(),"grupo",e.getGrupo(),"pacientes_por_turno",e.getPacientesPorTurno(),"ativo",e.isAtivo()));
            case CotaMensal c -> new Estado("cota_mensal",c.getId(),Map.of("quantidade_cota_limite",c.getQtdCotaLimite(),"consumo",c.getConsumo()));
            case AgendamentoSessao s -> new Estado("agendamento_sessao",s.getId(),Map.of("data_agendada",s.getDataAgendada().toString(),
                    "status",s.getStatus(),"status_presenca",s.getStatusPresenca(),"escala_atendimento_id",s.getEscalaAtendimento().getId()));
            case DataDisponivelRealocacao v -> new Estado("data_disponivel_realocacao",v.getId(),Map.of("status",v.getStatus(),"data_disponivel",v.getDataDisponivel().toString()));
            case PlanoTratamento p -> new Estado("plano_tratamento",p.getId(),Map.of("status_plano",p.getStatusPlano()));
            default -> throw new IllegalArgumentException("Entidade sem configuração de auditoria.");
        };
    }
}
