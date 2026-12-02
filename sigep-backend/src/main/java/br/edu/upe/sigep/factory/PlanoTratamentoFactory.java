package br.edu.upe.sigep.factory;

import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.entity.SolicitacaoAgendamento;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.StatusTratamento;

import java.time.LocalDateTime;
import org.springframework.stereotype.Component;

/** Cria o plano, sem conhecer persistência ou a criação das sessões. */
@Component
public class PlanoTratamentoFactory {
    public PlanoTratamento criar(SolicitacaoAgendamento solicitacao, Usuario aprovador,
                                 LocalDateTime agora) {
        if (solicitacao == null || aprovador == null || agora == null) {
            throw new IllegalArgumentException("Solicitação, aprovador e data de aprovação são obrigatórios.");
        }
        PlanoTratamento plano = new PlanoTratamento();
        plano.setSolicitacao(solicitacao);
        plano.setAprovadoPor(aprovador);
        plano.setStatusPlano(StatusTratamento.ATIVO);
        plano.setCriadoEm(agora);
        plano.setAprovadoEm(agora);
        return plano;
    }
}
