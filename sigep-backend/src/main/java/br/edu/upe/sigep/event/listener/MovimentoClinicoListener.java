package br.edu.upe.sigep.event.listener;

import br.edu.upe.sigep.event.MovimentoClinico;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import java.util.ArrayList;
import java.util.List;
import static br.edu.upe.sigep.enums.PerfilUsuario.*;

@Component
@RequiredArgsConstructor
public class MovimentoClinicoListener {
    private final UsuarioRepository usuarios;
    private final NotificacaoUsuarioService notificacoes;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void distribuir(MovimentoClinico evento) {
        var destinatarios = switch (evento.tipo()) {
            case SOLICITACAO_APROVADA, SOLICITACAO_REJEITADA -> List.of(evento.solicitante());
            case SOLICITACAO_CRIADA, SOLICITACAO_REENVIADA, PENDENCIA_COMPLEMENTAR -> usuarios.buscarIdsAtivosPorPerfis(List.of(COORDENADOR));
            case REALOCACAO_EFETUADA -> {
                var ids = new ArrayList<>(usuarios.buscarIdsAtivosPorPerfis(List.of(COORDENADOR)));
                ids.add(evento.solicitante());
                yield ids;
            }
            case CONCLUIDO, CANCELADO_ABSENTEISMO, ENCERRADO_INCOMPLETO, CANCELADO_MANUAL -> usuarios.buscarIdsAtivosPorPerfis(List.of(COORDENADOR,FUNCIONARIO));
            default -> throw new IllegalArgumentException("Tipo de movimento clínico desconhecido.");
        };
        notificacoes.distribuirPorOcorrencia(evento.tipo(),evento.chave(),destinatarios,evento.mensagem(),evento.plano());
    }
}
