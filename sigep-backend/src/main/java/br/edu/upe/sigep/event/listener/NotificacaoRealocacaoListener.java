package br.edu.upe.sigep.event.listener;

import br.edu.upe.sigep.event.VagaDisponibilizadaEvent;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;
import java.util.List;

import static br.edu.upe.sigep.enums.PerfilUsuario.COORDENADOR;
import static br.edu.upe.sigep.enums.PerfilUsuario.FUNCIONARIO;
import static br.edu.upe.sigep.enums.TipoNotificacao.DATAS_DISPONIVEIS;

@Component
@RequiredArgsConstructor
public class NotificacaoRealocacaoListener {

    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private final UsuarioRepository usuarios;
    private final NotificacaoUsuarioService notificacoes;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void aoDisponibilizarVaga(VagaDisponibilizadaEvent evento) {
        var destinatarios = usuarios.buscarIdsAtivosPorPerfis(List.of(COORDENADOR, FUNCIONARIO));
        String mensagem = "Há uma vaga para realocação em %s na escala %d."
                .formatted(evento.dataDisponivel().format(FORMATO_DATA), evento.escalaId());
        notificacoes.distribuirPorOcorrencia(DATAS_DISPONIVEIS, evento.disponibilidadeId(), destinatarios,
                mensagem, null);
    }
}
