package br.edu.upe.sigep.factory;

import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.entity.SolicitacaoAgendamento;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.StatusTratamento;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PlanoTratamentoFactoryTest {
    @Test
    void criaPlanoAtivoVinculadoSemPersistir() {
        SolicitacaoAgendamento solicitacao = new SolicitacaoAgendamento();
        Usuario aprovador = new Usuario();
        LocalDateTime agora = LocalDateTime.of(2026, 12, 1, 10, 0);

        PlanoTratamento plano = new PlanoTratamentoFactory().criar(solicitacao, aprovador, agora);

        assertEquals(StatusTratamento.ATIVO, plano.getStatusPlano());
        assertSame(solicitacao, plano.getSolicitacao());
        assertSame(aprovador, plano.getAprovadoPor());
        assertEquals(agora, plano.getCriadoEm());
        assertEquals(agora, plano.getAprovadoEm());
        assertNull(plano.getId());
    }
}
