package br.edu.upe.sigep.patterns.builder;

import br.edu.upe.sigep.dto.response.AgendamentoSessaoResponseDTO;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Reúne os dados da resposta de agendamento de sessão por meio de métodos fluentes.
 */
public final class AgendamentoSessaoResponseDTOBuilder {

    private Long id;
    private Short numeroSessao;
    private LocalDate dataAgendada;
    private StatusSessao status;
    private StatusPresenca statusPresenca;
    private LocalDateTime presencaRegistradaEm;
    private LocalDateTime canceladoEm;
    private String motivoCancelamento;
    private LocalDateTime criadoEm;
    private Long planoTratamentoId;
    private Long pacienteId;
    private String pacienteNome;
    private Long especialidadeId;
    private String especialidadeNome;
    private Long escalaAtendimentoId;
    private Long profissionalId;
    private String profissionalNome;
    private Long presencaRegistradaPorId;
    private String presencaRegistradaPorNome;

    public AgendamentoSessaoResponseDTOBuilder id(Long id) {
        this.id = id;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder numeroSessao(Short numeroSessao) {
        this.numeroSessao = numeroSessao;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder dataAgendada(LocalDate dataAgendada) {
        this.dataAgendada = dataAgendada;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder status(StatusSessao status) {
        this.status = status;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder statusPresenca(StatusPresenca statusPresenca) {
        this.statusPresenca = statusPresenca;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder presencaRegistradaEm(LocalDateTime presencaRegistradaEm) {
        this.presencaRegistradaEm = presencaRegistradaEm;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder canceladoEm(LocalDateTime canceladoEm) {
        this.canceladoEm = canceladoEm;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder motivoCancelamento(String motivoCancelamento) {
        this.motivoCancelamento = motivoCancelamento;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder criadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder planoTratamentoId(Long planoTratamentoId) {
        this.planoTratamentoId = planoTratamentoId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder pacienteId(Long pacienteId) {
        this.pacienteId = pacienteId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder pacienteNome(String pacienteNome) {
        this.pacienteNome = pacienteNome;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder especialidadeId(Long especialidadeId) {
        this.especialidadeId = especialidadeId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder especialidadeNome(String especialidadeNome) {
        this.especialidadeNome = especialidadeNome;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder escalaAtendimentoId(Long escalaAtendimentoId) {
        this.escalaAtendimentoId = escalaAtendimentoId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder profissionalId(Long profissionalId) {
        this.profissionalId = profissionalId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder profissionalNome(String profissionalNome) {
        this.profissionalNome = profissionalNome;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder presencaRegistradaPorId(Long presencaRegistradaPorId) {
        this.presencaRegistradaPorId = presencaRegistradaPorId;
        return this;
    }

    public AgendamentoSessaoResponseDTOBuilder presencaRegistradaPorNome(String presencaRegistradaPorNome) {
        this.presencaRegistradaPorNome = presencaRegistradaPorNome;
        return this;
    }

    /**
     * Cria um novo DTO imutável com os valores configurados neste Builder.
     *
     * @return a resposta de agendamento de sessão
     */
    public AgendamentoSessaoResponseDTO build() {
        return new AgendamentoSessaoResponseDTO(
                id,
                numeroSessao,
                dataAgendada,
                status,
                statusPresenca,
                presencaRegistradaEm,
                canceladoEm,
                motivoCancelamento,
                criadoEm,
                planoTratamentoId,
                pacienteId,
                pacienteNome,
                especialidadeId,
                especialidadeNome,
                escalaAtendimentoId,
                profissionalId,
                profissionalNome,
                presencaRegistradaPorId,
                presencaRegistradaPorNome
        );
    }
}
