package br.edu.upe.sigep.event;

import java.time.LocalDate;

public record VagaDisponibilizadaEvent(Long disponibilidadeId, Long escalaId, LocalDate dataDisponivel) {
}
