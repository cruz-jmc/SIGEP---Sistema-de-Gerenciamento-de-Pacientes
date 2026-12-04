package br.edu.upe.sigep.mapper;

import br.edu.upe.sigep.entity.Auditoria;
import br.edu.upe.sigep.dto.response.AuditoriaResponseDTO;

public final class AuditoriaMapper {

    private AuditoriaMapper() {
    }

    public static AuditoriaResponseDTO toResponse(
            Auditoria entidade) {

        return new AuditoriaResponseDTO(
                entidade.getId(),

                entidade.getUsuario() == null
                        ? null
                        : entidade.getUsuario().getId(),

                entidade.getTabelaNome(),
                entidade.getRegistroId(),
                entidade.getAcao(),
                entidade.getDadosAnteriores(),
                entidade.getDadosNovos(),
                entidade.getCriadoEm(), entidade.getAtor(), entidade.getJustificativa()
        );
    }
}