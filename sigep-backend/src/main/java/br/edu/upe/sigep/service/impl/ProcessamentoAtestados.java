package br.edu.upe.sigep.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="sigep.recuperar-coordenador",havingValue="false",matchIfMissing=true)
@RequiredArgsConstructor
public class ProcessamentoAtestados {
    private final JdbcTemplate jdbc;
    private final FrequenciaPlano frequencia;

    @Scheduled(fixedDelayString="${sigep.prazo.intervalo-ms:60000}")
    public void processar() {
        var planos=jdbc.queryForList("""
                select distinct plano_id from agendamento_sessao where status_presenca='FALTA_PENDENTE_JUSTIFICATIVA'
                and prazo_atestado<=now() order by plano_id
                """, Long.class);
        planos.forEach(frequencia::processarPrazo);
    }
}
