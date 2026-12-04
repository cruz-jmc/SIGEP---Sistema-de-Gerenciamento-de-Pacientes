package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.SolicitacaoAgendamento;
import br.edu.upe.sigep.enums.Grupos;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PreviaAgendamento {
    private final JdbcTemplate jdbc;

    public PreviaAgendamento(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record DataPrevista(LocalDate data, Long escalaId, String conflito) {}
    public record Resultado(Grupos grupo, Long profissionalId, List<DataPrevista> datas) {}

    public Resultado calcular(SolicitacaoAgendamento s, Long profissional, List<LocalDate> datas) {
        var linhas = jdbc.query("""
                with datas as (
                    select d::date dia, ordem from unnest(?::date[]) with ordinality t(d,ordem)
                ), opcoes as (
                    select g.grupo,p.id profissional,d.dia,d.ordem,
                           e.id escala,e.pacientes_por_turno capacidade,
                           (select count(*) from agendamento_sessao a where a.escala_atendimento_id=e.id
                              and a.data_agendada=d.dia and a.status='AGENDADA') ocupadas,
                           c.quantidade_cota_limite-c.consumo saldo,
                           row_number() over(partition by g.grupo,p.id,date_trunc('month',d.dia) order by d.ordem) demanda,
                           exists(select from agendamento_sessao a join plano_tratamento pt on pt.id=a.plano_id
                              join escala_atendimento x on x.id=a.escala_atendimento_id
                              where pt.paciente_id=? and a.status='AGENDADA' and a.data_agendada=d.dia and x.turno=?) choque
                    from (values('GRUPO_A'),('GRUPO_B')) g(grupo) cross join datas d
                    left join profissional p on p.especialidade_id=? and p.ativo and (?::bigint is null or p.id=?)
                    left join lateral (select * from escala_atendimento e where e.profissional_id=p.id
                       and e.ativo and e.grupo=g.grupo and e.turno=? and e.dia_semana=extract(dow from d.dia)
                       and d.dia between e.vigencia_inicio and e.vigencia_fim order by e.id limit 1) e on true
                    left join cota_mensal c on c.especialidade_id=? and c.ano_referencia=extract(year from d.dia)
                        and c.mes_referencia=extract(month from d.dia)
                ), conflitos as (
                    select *, case when dia < (now() at time zone 'America/Recife')::date then 'DATA_PASSADA'
                        when escala is null then 'SEM_ESCALA' when choque then 'CONFLITO_PACIENTE'
                        when ocupadas>=capacidade then 'CAPACIDADE' when coalesce(saldo,0)<demanda then 'COTA'
                        end conflito from opcoes
                ), escolha as (
                    select grupo,profissional from conflitos group by grupo,profissional
                    order by count(conflito),avg(ocupadas::numeric/nullif(capacidade,0)),grupo,profissional limit 1
                )
                select c.* from conflitos c join escolha e on e.grupo=c.grupo
                    and e.profissional is not distinct from c.profissional order by ordem
                """, (rs,i) -> new Linha(Grupos.valueOf(rs.getString("grupo")),rs.getObject("profissional",Long.class),
                    new DataPrevista(rs.getObject("dia",LocalDate.class),rs.getObject("escala",Long.class),rs.getString("conflito"))),
                datas.stream().map(LocalDate::toString).collect(java.util.stream.Collectors.joining(",", "{", "}")),s.getPaciente().getId(),s.getTurno(),s.getEspecialidade().getId(),
                profissional,profissional,s.getTurno(),s.getEspecialidade().getId());
        return new Resultado(linhas.getFirst().grupo(), linhas.getFirst().profissional(), linhas.stream().map(Linha::data).toList());
    }

    private record Linha(Grupos grupo, Long profissional, DataPrevista data) {}

    public static List<LocalDate> datasPadrao(LocalDate primeira) {
        return IntStream.range(0,10).mapToObj(i -> primeira.plusDays(15L*i)).toList();
    }
}
