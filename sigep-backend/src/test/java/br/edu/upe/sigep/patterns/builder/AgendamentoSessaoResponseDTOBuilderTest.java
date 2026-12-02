package br.edu.upe.sigep.patterns.builder;

import br.edu.upe.sigep.dto.response.AgendamentoSessaoResponseDTO;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class AgendamentoSessaoResponseDTOBuilderTest {

    private static final LocalDate DATA_AGENDADA = LocalDate.of(2026, 11, 19);
    private static final LocalDateTime CRIADO_EM = DATA_AGENDADA.atTime(8, 10, 11);
    private static final LocalDateTime PRESENCA_REGISTRADA_EM = DATA_AGENDADA.atTime(9, 20, 21);
    private static final LocalDateTime CANCELADO_EM = DATA_AGENDADA.atTime(10, 30, 31);

    @Test
    void devePreencherOsDezenoveComponentesComoOConstrutorCanonico() {
        var esperado = new AgendamentoSessaoResponseDTO(
                101L, (short) 2, DATA_AGENDADA, StatusSessao.CANCELADA, StatusPresenca.COMPARECEU,
                PRESENCA_REGISTRADA_EM, CANCELADO_EM, "Motivo de teste", CRIADO_EM,
                201L, 301L, "Paciente de teste", 401L, "Especialidade de teste", 501L,
                601L, "Profissional de teste", 701L, "Responsável de teste"
        );

        assertEquals(esperado, builderCompleto().build());
    }

    @Test
    void devePreservarOpcionaisNulosConfiguradosOuOmitidos() {
        var resultado = builderCompleto()
                .presencaRegistradaEm(null)
                .canceladoEm(null)
                .motivoCancelamento(null)
                .presencaRegistradaPorId(null)
                .presencaRegistradaPorNome(null)
                .build();
        var comOpcionaisOmitidos = new AgendamentoSessaoResponseDTOBuilder()
                .id(101L)
                .numeroSessao((short) 2)
                .dataAgendada(DATA_AGENDADA)
                .status(StatusSessao.CANCELADA)
                .statusPresenca(StatusPresenca.COMPARECEU)
                .criadoEm(CRIADO_EM)
                .planoTratamentoId(201L)
                .pacienteId(301L)
                .pacienteNome("Paciente de teste")
                .especialidadeId(401L)
                .especialidadeNome("Especialidade de teste")
                .escalaAtendimentoId(501L)
                .profissionalId(601L)
                .profissionalNome("Profissional de teste")
                .build();
        var esperado = new AgendamentoSessaoResponseDTO(
                101L, (short) 2, DATA_AGENDADA, StatusSessao.CANCELADA, StatusPresenca.COMPARECEU,
                null, null, null, CRIADO_EM, 201L, 301L, "Paciente de teste", 401L,
                "Especialidade de teste", 501L, 601L, "Profissional de teste", null, null
        );

        assertEquals(esperado, resultado);
        assertEquals(esperado, comOpcionaisOmitidos);
    }

    @Test
    void deveConstruirOMesmoDtoAoConfigurarOsComponentesNaOrdemInversa() {
        var ordemInversa = new AgendamentoSessaoResponseDTOBuilder()
                .presencaRegistradaPorNome("Responsável de teste")
                .presencaRegistradaPorId(701L)
                .profissionalNome("Profissional de teste")
                .profissionalId(601L)
                .escalaAtendimentoId(501L)
                .especialidadeNome("Especialidade de teste")
                .especialidadeId(401L)
                .pacienteNome("Paciente de teste")
                .pacienteId(301L)
                .planoTratamentoId(201L)
                .criadoEm(CRIADO_EM)
                .motivoCancelamento("Motivo de teste")
                .canceladoEm(CANCELADO_EM)
                .presencaRegistradaEm(PRESENCA_REGISTRADA_EM)
                .statusPresenca(StatusPresenca.COMPARECEU)
                .status(StatusSessao.CANCELADA)
                .dataAgendada(DATA_AGENDADA)
                .numeroSessao((short) 2)
                .id(101L)
                .build();

        assertEquals(builderCompleto().build(), ordemInversa);
    }

    @Test
    void deveManterEstadoIndependenteEntreInstanciasDoBuilder() {
        var primeiroBuilder = builderCompleto();
        var segundoBuilder = new AgendamentoSessaoResponseDTOBuilder();

        assertSame(segundoBuilder, segundoBuilder.id(102L));
        var segundo = segundoBuilder.build();
        var primeiro = primeiroBuilder.build();

        assertNotSame(primeiro, segundo);
        assertEquals(101L, primeiro.id());
        assertEquals(301L, primeiro.pacienteId());
        assertEquals(102L, segundo.id());
        assertNull(segundo.pacienteId());
    }

    @Test
    void deveGerarNovoProdutoSemAlterarOAnteriorAoReutilizarOBuilder() {
        var builder = builderCompleto();
        var primeiro = builder.build();

        var segundo = builder.id(103L).pacienteNome("Outro paciente").build();

        assertNotSame(primeiro, segundo);
        assertEquals(builderCompleto().build(), primeiro);
        assertEquals(103L, segundo.id());
        assertEquals("Outro paciente", segundo.pacienteNome());
    }

    private static AgendamentoSessaoResponseDTOBuilder builderCompleto() {
        return new AgendamentoSessaoResponseDTOBuilder()
                .id(101L)
                .numeroSessao((short) 2)
                .dataAgendada(DATA_AGENDADA)
                .status(StatusSessao.CANCELADA)
                .statusPresenca(StatusPresenca.COMPARECEU)
                .presencaRegistradaEm(PRESENCA_REGISTRADA_EM)
                .canceladoEm(CANCELADO_EM)
                .motivoCancelamento("Motivo de teste")
                .criadoEm(CRIADO_EM)
                .planoTratamentoId(201L)
                .pacienteId(301L)
                .pacienteNome("Paciente de teste")
                .especialidadeId(401L)
                .especialidadeNome("Especialidade de teste")
                .escalaAtendimentoId(501L)
                .profissionalId(601L)
                .profissionalNome("Profissional de teste")
                .presencaRegistradaPorId(701L)
                .presencaRegistradaPorNome("Responsável de teste");
    }
}
