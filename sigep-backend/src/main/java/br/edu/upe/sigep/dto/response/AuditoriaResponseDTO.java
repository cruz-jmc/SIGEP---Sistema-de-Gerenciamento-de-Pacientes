package br.edu.upe.sigep.dto.response;

import java.time.LocalDateTime;

public record AuditoriaResponseDTO(

        Long id,
        Long usuarioId,
        String tabelaNome,
        Long registroId,
        String acao,
        String dadosAnteriores,
        String dadosNovos,
        LocalDateTime criadoEm,
        String ator,
        String justificativa

) {
}