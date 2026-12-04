package br.edu.upe.sigep.mapper;

import br.edu.upe.sigep.dto.response.AgendamentoSessaoResponseDTO;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.entity.EscalaAtendimento;
import br.edu.upe.sigep.entity.Especialidade;
import br.edu.upe.sigep.entity.Paciente;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.entity.Profissional;
import br.edu.upe.sigep.entity.SolicitacaoAgendamento;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AgendamentoSessaoMapperTest {

    private static final LocalDate DATA_AGENDADA = LocalDate.of(2026, 11, 19);
    private static final LocalDateTime CRIADO_EM = DATA_AGENDADA.atTime(8, 10, 11);
    private static final LocalDateTime PRESENCA_REGISTRADA_EM = DATA_AGENDADA.atTime(9, 20, 21);
    private static final LocalDateTime CANCELADO_EM = DATA_AGENDADA.atTime(10, 30, 31);

    private final AgendamentoSessaoMapper mapper = new AgendamentoSessaoMapper();

    @Test
    void deveMapearTodosOsComponentesComRelacionamentosPreenchidos() {
        assertEquals(dtoCompleto(), mapper.toResponseDTO(sessaoCompleta()));
    }

    @Test
    void deveMapearRelacionamentosAusentesSemReutilizarValoresDaChamadaAnterior() {
        var respostaCompleta = mapper.toResponseDTO(sessaoCompleta());

        assertEquals(dtoSemRelacionamentos(), mapper.toResponseDTO(sessaoSemRelacionamentos()));
        assertEquals(dtoCompleto(), respostaCompleta);
    }

    @Test
    void devePreservarPlanoEEscalaQuandoSeusRelacionamentosEstaoAusentes() {
        var sessao = sessaoCompleta();
        sessao.getPlanoTratamento().setSolicitacao(null);
        sessao.getEscalaAtendimento().setProfissional(null);

        assertEquals(new AgendamentoSessaoResponseDTO(
                101L, (short) 2, DATA_AGENDADA, StatusSessao.CANCELADA, StatusPresenca.COMPARECEU,
                PRESENCA_REGISTRADA_EM, CANCELADO_EM, "Motivo de teste", CRIADO_EM,
                201L, null, null, null, null, 501L, null, null, 701L, "Responsável de teste"
        ), mapper.toResponseDTO(sessao));
    }

    @Test
    void deveMapearPacienteEEspecialidadeIndependentemente() {
        var semPaciente = sessaoCompleta();
        semPaciente.getPlanoTratamento().getSolicitacao().setPaciente(null);
        var respostaSemPaciente = mapper.toResponseDTO(semPaciente);

        assertNull(respostaSemPaciente.pacienteId());
        assertNull(respostaSemPaciente.pacienteNome());
        assertEquals(401L, respostaSemPaciente.especialidadeId());
        assertEquals("Especialidade de teste", respostaSemPaciente.especialidadeNome());

        var semEspecialidade = sessaoCompleta();
        semEspecialidade.getPlanoTratamento().getSolicitacao().setEspecialidade(null);
        var respostaSemEspecialidade = mapper.toResponseDTO(semEspecialidade);

        assertEquals(301L, respostaSemEspecialidade.pacienteId());
        assertEquals("Paciente de teste", respostaSemEspecialidade.pacienteNome());
        assertNull(respostaSemEspecialidade.especialidadeId());
        assertNull(respostaSemEspecialidade.especialidadeNome());
    }

    @Test
    void deveSerializarAsDezenovePropriedadesComNomesTiposEValoresEsperados() {
        verificarJson(mapper.toResponseDTO(sessaoCompleta()), dtoCompleto(), """
                {
                  "id": 101,
                  "numeroSessao": 2,
                  "dataAgendada": "2026-11-19",
                  "status": "CANCELADA",
                  "statusPresenca": "COMPARECEU",
                  "presencaRegistradaEm": "2026-11-19T09:20:21",
                  "canceladoEm": "2026-11-19T10:30:31",
                  "motivoCancelamento": "Motivo de teste",
                  "criadoEm": "2026-11-19T08:10:11",
                  "planoTratamentoId": 201,
                  "pacienteId": 301,
                  "pacienteNome": "Paciente de teste",
                  "especialidadeId": 401,
                  "especialidadeNome": "Especialidade de teste",
                  "escalaAtendimentoId": 501,
                  "profissionalId": 601,
                  "profissionalNome": "Profissional de teste",
                  "presencaRegistradaPorId": 701,
                  "presencaRegistradaPorNome": "Responsável de teste"
                }
                """);
    }

    @Test
    void deveManterNoJsonAsPropriedadesComValorNulo() {
        verificarJson(mapper.toResponseDTO(sessaoSemRelacionamentos()), dtoSemRelacionamentos(), """
                {
                  "id": 102,
                  "numeroSessao": 3,
                  "dataAgendada": "2026-11-19",
                  "status": "AGENDADA",
                  "statusPresenca": "PENDENTE",
                  "presencaRegistradaEm": null,
                  "canceladoEm": null,
                  "motivoCancelamento": null,
                  "criadoEm": "2026-11-19T08:10:11",
                  "planoTratamentoId": null,
                  "pacienteId": null,
                  "pacienteNome": null,
                  "especialidadeId": null,
                  "especialidadeNome": null,
                  "escalaAtendimentoId": null,
                  "profissionalId": null,
                  "profissionalNome": null,
                  "presencaRegistradaPorId": null,
                  "presencaRegistradaPorNome": null
                }
                """);
    }

    private static void verificarJson(AgendamentoSessaoResponseDTO resposta,
                                      AgendamentoSessaoResponseDTO referencia, String jsonEsperado) {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .run(contexto -> {
                    var jackson = contexto.getBean(JsonMapper.class);
                    var json = jackson.readTree(jackson.writeValueAsString(resposta));
                    assertEquals(jackson.readTree(jsonEsperado), json);
                    assertEquals(jackson.readTree(jackson.writeValueAsString(referencia)), json);
                });
    }

    private static AgendamentoSessao sessaoCompleta() {
        var paciente = new Paciente();
        paciente.setId(301L);
        paciente.setNomeCompleto("Paciente de teste");

        var especialidade = new Especialidade();
        especialidade.setId(401L);
        especialidade.setNome("Especialidade de teste");

        var solicitacao = new SolicitacaoAgendamento();
        solicitacao.setPaciente(paciente);
        solicitacao.setEspecialidade(especialidade);

        var plano = new PlanoTratamento();
        plano.setId(201L);
        plano.setSolicitacao(solicitacao);

        var profissional = new Profissional();
        profissional.setId(601L);
        profissional.setNome("Profissional de teste");

        var escala = new EscalaAtendimento();
        escala.setId(501L);
        escala.setProfissional(profissional);

        var registradoPor = new Usuario();
        registradoPor.setId(701L);
        registradoPor.setNome("Responsável de teste");

        return new AgendamentoSessao(null, "INICIAL", null, null, 101L, plano, escala, (short) 2, DATA_AGENDADA,
                StatusSessao.CANCELADA, StatusPresenca.COMPARECEU, PRESENCA_REGISTRADA_EM,
                CANCELADO_EM, "Motivo de teste", CRIADO_EM, registradoPor);
    }

    private static AgendamentoSessao sessaoSemRelacionamentos() {
        return new AgendamentoSessao(null, "INICIAL", null, null, 102L, null, null, (short) 3, DATA_AGENDADA,
                StatusSessao.AGENDADA, StatusPresenca.PENDENTE, null, null, null, CRIADO_EM, null);
    }

    private static AgendamentoSessaoResponseDTO dtoCompleto() {
        return new AgendamentoSessaoResponseDTO(
                101L, (short) 2, DATA_AGENDADA, StatusSessao.CANCELADA, StatusPresenca.COMPARECEU,
                PRESENCA_REGISTRADA_EM, CANCELADO_EM, "Motivo de teste", CRIADO_EM,
                201L, 301L, "Paciente de teste", 401L, "Especialidade de teste", 501L,
                601L, "Profissional de teste", 701L, "Responsável de teste"
        );
    }

    private static AgendamentoSessaoResponseDTO dtoSemRelacionamentos() {
        return new AgendamentoSessaoResponseDTO(
                102L, (short) 3, DATA_AGENDADA, StatusSessao.AGENDADA, StatusPresenca.PENDENTE,
                null, null, null, CRIADO_EM, null, null, null, null, null, null, null, null, null, null
        );
    }
}
