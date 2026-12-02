package br.edu.upe.sigep.event;

/** Publicado quando o plano atinge oito comparecimentos válidos. */
public record SessaoConcluidaEvent(Long planoId, Long sessaoId) {
}
