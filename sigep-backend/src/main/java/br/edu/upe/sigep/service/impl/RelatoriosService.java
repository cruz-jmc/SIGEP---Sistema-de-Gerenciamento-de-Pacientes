package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSolicitacao;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('FUNCIONARIO','COORDENADOR')")
public class RelatoriosService {
    private final NamedParameterJdbcTemplate jdbc;
    private final UsuarioAutenticadoResolver usuario;

    public record Filtro(int ano,int mes,Long especialidade,Long profissional,StatusPresenca status) {
        MapSqlParameterSource parametros() {
            if(ano<1 || ano>9998 || mes<1 || mes>12) throw new IllegalArgumentException("Competência inválida.");
            var periodo=YearMonth.of(ano,mes);
            return new MapSqlParameterSource("inicio",periodo.atDay(1)).addValue("fim",periodo.plusMonths(1).atDay(1))
                    .addValue("especialidade",especialidade,java.sql.Types.BIGINT)
                    .addValue("profissional",profissional,java.sql.Types.BIGINT)
                    .addValue("status",status==null?null:status.name(),java.sql.Types.VARCHAR);
        }
    }
    private static final String SESSOES = """
            from agendamento_sessao a join escala_atendimento e on e.id=a.escala_atendimento_id
            join profissional pr on pr.id=e.profissional_id join especialidade esp on esp.id=e.especialidade_id
            join plano_tratamento pt on pt.id=a.plano_id join paciente pa on pa.id=pt.paciente_id
            where a.data_agendada>=:inicio and a.data_agendada<:fim
            and (:profissional is null or pr.id=:profissional) and (:especialidade is null or esp.id=:especialidade)
            and (:status is null or a.status_presenca=:status)
            """;
    public List<Map<String,Object>> agenda(Filtro filtro) {
        return jdbc.queryForList("""
                select a.id,a.plano_id,a.data_agendada,a.numero_sessao,a.natureza,a.status,a.status_presenca,
                pa.id paciente_id,pa.nome_completo paciente,pr.id profissional_id,pr.nome profissional,
                esp.id especialidade_id,esp.nome especialidade,e.turno,e.grupo,e.hora_inicio,e.hora_fim
                """+SESSOES+" order by a.data_agendada,e.hora_inicio,pr.nome,pa.nome_completo,a.id",filtro.parametros());
    }

    public record Frequencia(Map<String,Object> totais,List<Map<String,Object>> matriz) {}
    public Frequencia frequencia(Filtro filtro) {
        var params=filtro.parametros();
        var totais=jdbc.queryForMap("""
                with contagem as (select count(*) filter(where a.status_presenca='COMPARECEU') presencas,
                count(*) filter(where a.status_presenca='FALTA_JUSTIFICADA_POR_ATESTADO') justificadas,
                count(*) filter(where a.status_presenca='FALTA_NAO_JUSTIFICADA') injustificadas,
                count(*) filter(where a.status_presenca='FALTA_PENDENTE_JUSTIFICATIVA') aguardando_atestado
                """+SESSOES+"""
                and a.status='AGENDADA'), resumo as (select *,justificadas+injustificadas+aguardando_atestado faltas from contagem)
                select *,round(100.0*presencas/nullif(presencas+faltas,0),2) percentual_presenca,
                round(100.0*faltas/nullif(presencas+faltas,0),2) percentual_falta from resumo
                """,params);
        var matriz=jdbc.queryForList("""
                with dias as (select generate_series(cast(:inicio as date),cast(:fim as date)-1,interval '1 day')::date dia),
                pares as (select distinct pr.id profissional_id,pr.nome profissional,esp.id especialidade_id,esp.nome especialidade
                from escala_atendimento e join profissional pr on pr.id=e.profissional_id join especialidade esp on esp.id=e.especialidade_id
                where e.vigencia_inicio<:fim and e.vigencia_fim>=:inicio and (:profissional is null or pr.id=:profissional)
                and (:especialidade is null or esp.id=:especialidade)
                union select pr.id,pr.nome,esp.id,esp.nome
                """+SESSOES+"""
                ), valores as (select a.data_agendada dia,pr.id profissional_id,esp.id especialidade_id,count(*) sessoes,
                count(*) filter(where a.status_presenca='COMPARECEU') presencas,count(*) filter(where a.status_presenca like 'FALTA%') faltas
                """+SESSOES+"""
                and a.status='AGENDADA' group by 1,2,3)
                select p.*,d.dia,coalesce(v.sessoes,0) sessoes,coalesce(v.presencas,0) presencas,coalesce(v.faltas,0) faltas
                from pares p cross join dias d left join valores v on v.dia=d.dia and v.profissional_id=p.profissional_id
                and v.especialidade_id=p.especialidade_id order by p.profissional,p.especialidade,p.profissional_id,p.especialidade_id,d.dia
                """,params);
        return new Frequencia(totais,matriz);
    }

    public List<Map<String,Object>> cotas(Filtro filtro) {
        return jdbc.queryForList("""
                select c.id,e.nome especialidade,e.id especialidade_id,c.quantidade_cota_limite limite,c.consumo,
                c.quantidade_cota_limite-c.consumo saldo,round(100.0*c.consumo/nullif(c.quantidade_cota_limite,0),2) percentual
                from cota_mensal c join especialidade e on e.id=c.especialidade_id
                where c.ano_referencia=:ano and c.mes_referencia=:mes and (:especialidade is null or e.id=:especialidade)
                order by e.nome,e.id
                """,filtro.parametros().addValue("ano",filtro.ano()).addValue("mes",filtro.mes()));
    }

    public Map<String,Object> solicitacoes(Filtro filtro, Long funcionario,StatusSolicitacao status) {
        var ator=usuario.resolver();
        if(ator.getPerfil()==br.edu.upe.sigep.enums.PerfilUsuario.FUNCIONARIO) {
            if(funcionario!=null && !funcionario.equals(ator.getId())) throw new org.springframework.security.access.AccessDeniedException("Indicador de outro funcionário.");
            funcionario=ator.getId();
        }
        return jdbc.queryForMap("""
                with contagem as (select count(*) total,count(*) filter(where status_solicitacao='PENDENTE') pendentes,
                count(*) filter(where status_solicitacao='APROVADA') aprovadas,count(*) filter(where status_solicitacao='REJEITADA') rejeitadas
                from solicitacao_agendamento where criado_em>=:inicio and criado_em<:fim
                and (:autor is null or cadastrado_por=:autor) and (:especialidade is null or especialidade_id=:especialidade)
                and (:profissional is null or profissional_solicitado_id=:profissional)
                and (:situacao is null or status_solicitacao=:situacao))
                select *,round(100.0*aprovadas/nullif(aprovadas+rejeitadas,0),2) percentual_aprovacao from contagem
                """,filtro.parametros().addValue("autor",funcionario,java.sql.Types.BIGINT)
                .addValue("situacao",status==null?null:status.name(),java.sql.Types.VARCHAR));
    }
}
