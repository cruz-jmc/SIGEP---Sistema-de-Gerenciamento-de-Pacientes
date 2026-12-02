package br.edu.upe.sigep.event.listener;

import br.edu.upe.sigep.event.SessaoConcluidaEvent;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import static br.edu.upe.sigep.enums.PerfilUsuario.COORDENADOR;
import static br.edu.upe.sigep.enums.PerfilUsuario.FUNCIONARIO;
import static br.edu.upe.sigep.enums.TipoNotificacao.ALERTA_OITAVA_SESSAO;

@Component
@RequiredArgsConstructor
public class NotificacaoSessaoListener {

    private final UsuarioRepository usuarios;
    private final NotificacaoUsuarioService notificacoes;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void aoConcluirSessao(SessaoConcluidaEvent evento) {
        var destinatarios = usuarios.buscarIdsAtivosPorPerfis(List.of(COORDENADOR, FUNCIONARIO));
        notificacoes.distribuirPorOcorrencia(ALERTA_OITAVA_SESSAO, evento.planoId(), destinatarios,
                "O plano de tratamento atingiu oito comparecimentos confirmados.", evento.planoId());
    }
}
