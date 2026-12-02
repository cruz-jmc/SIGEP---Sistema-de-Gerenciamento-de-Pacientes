package br.edu.upe.sigep.mapper;

import br.edu.upe.sigep.dto.response.AgendamentoSessaoResponseDTO;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.patterns.builder.AgendamentoSessaoResponseDTOBuilder;
import org.springframework.stereotype.Component;

@Component
public final class AgendamentoSessaoMapper {

    public AgendamentoSessaoResponseDTO toResponseDTO(AgendamentoSessao entity) {
        var plano = entity.getPlanoTratamento();
        var solicitacao = plano != null ? plano.getSolicitacao() : null;
        var paciente = solicitacao != null ? solicitacao.getPaciente() : null;
        var especialidade = solicitacao != null ? solicitacao.getEspecialidade() : null;
        var escala = entity.getEscalaAtendimento();
        var profissional = escala != null ? escala.getProfissional() : null;
        var registradoPor = entity.getPresencaRegistradaPor();

        return new AgendamentoSessaoResponseDTOBuilder()
                .id(entity.getId())
                .numeroSessao(entity.getNumeroSessao())
                .dataAgendada(entity.getDataAgendada())
                .status(entity.getStatus())
                .statusPresenca(entity.getStatusPresenca())
                .presencaRegistradaEm(entity.getPresencaRegistradaEm())
                .canceladoEm(entity.getCanceladoEm())
                .motivoCancelamento(entity.getMotivoCancelamento())
                .criadoEm(entity.getCriadoEm())
                .planoTratamentoId(plano != null ? plano.getId() : null)
                .pacienteId(paciente != null ? paciente.getId() : null)
                .pacienteNome(paciente != null ? paciente.getNomeCompleto() : null)
                .especialidadeId(especialidade != null ? especialidade.getId() : null)
                .especialidadeNome(especialidade != null ? especialidade.getNome() : null)
                .escalaAtendimentoId(escala != null ? escala.getId() : null)
                .profissionalId(profissional != null ? profissional.getId() : null)
                .profissionalNome(profissional != null ? profissional.getNome() : null)
                .presencaRegistradaPorId(registradoPor != null ? registradoPor.getId() : null)
                .presencaRegistradaPorNome(registradoPor != null ? registradoPor.getNome() : null)
                .build();
    }
}
