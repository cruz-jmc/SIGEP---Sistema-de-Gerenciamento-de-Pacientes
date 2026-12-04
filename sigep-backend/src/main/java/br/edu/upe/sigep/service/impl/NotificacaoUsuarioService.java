package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.entity.NotificacaoUsuario;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.enums.TipoNotificacao;
import br.edu.upe.sigep.exception.NotificacaoNaoEncontradaException;
import br.edu.upe.sigep.mapper.NotificacaoUsuarioMapper;
import br.edu.upe.sigep.repository.NotificacaoUsuarioRepository;
import br.edu.upe.sigep.repository.PlanoTratamentoRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificacaoUsuarioService {

    private final NotificacaoUsuarioRepository notificacoes;
    private final UsuarioRepository usuarios;
    private final PlanoTratamentoRepository planos;

    @Transactional
    public void criar(Long destinatarioId, TipoNotificacao tipo, String mensagem, Long planoId) {
        persistirNotificacao(destinatarioId, tipo, mensagem, planoId,null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void distribuirPorOcorrencia(TipoNotificacao tipo, Long chaveOcorrencia,
                                       Collection<Long> destinatarios, String mensagem, Long planoId) {
        if (notificacoes.registrarOcorrencia(tipo.name(), chaveOcorrencia) == 0) {
            return;
        }
        for (Long destinatarioId : new LinkedHashSet<>(destinatarios)) {
            persistirNotificacao(destinatarioId, tipo, mensagem, planoId,chaveOcorrencia);
        }
    }

    private void persistirNotificacao(Long destinatarioId, TipoNotificacao tipo, String mensagem, Long planoId,Long chaveOcorrencia) {
        if (destinatarioId == null) {
            throw new IllegalArgumentException("O destinatário é obrigatório.");
        }
        if (tipo == null) {
            throw new IllegalArgumentException("O tipo da notificação é obrigatório.");
        }
        if (mensagem == null || mensagem.isBlank()) {
            throw new IllegalArgumentException("A mensagem da notificação é obrigatória.");
        }

        var destinatario = usuarios.findById(destinatarioId)
                .orElseThrow(() -> new IllegalArgumentException("Destinatário não encontrado."));
        PlanoTratamento plano = planoId == null ? null : planos.findById(planoId)
                .orElseThrow(() -> new IllegalArgumentException("Plano de tratamento não encontrado."));

        var notificacao = new NotificacaoUsuario();
        notificacao.setTipo(tipo);
        notificacao.setChaveOcorrencia(chaveOcorrencia);
        notificacao.setMensagem(mensagem);
        notificacao.setDestinatario(destinatario);
        notificacao.setPlano(plano);
        notificacao.setLida(false);
        notificacao.setCriadaEm(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
        notificacao.setLidoEm(null);
        notificacoes.save(notificacao);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and #destinatario == principal.id()")
    public void excluir(Long id, Long destinatario) {
        if (notificacoes.excluirPropria(id,destinatario)==0) throw new NotificacaoNaoEncontradaException();
    }

    @Transactional(readOnly = true)
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and #destinatarioId == principal.id()")
    public List<NotificacaoUsuarioResponseDTO> listarPorDestinatario(Long destinatarioId) {
        return notificacoes.findByDestinatarioIdOrderByCriadaEmDescIdDesc(destinatarioId)
                .stream()
                .map(NotificacaoUsuarioMapper::toResponse)
                .toList();
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated() and #destinatarioId == principal.id()")
    public NotificacaoUsuarioResponseDTO marcarComoLida(Long id, Long destinatarioId) {
        var lidoEm = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        notificacoes.marcarComoLidaSeNaoLida(id, destinatarioId, lidoEm);
        return notificacoes.findByIdAndDestinatarioId(id, destinatarioId)
                .map(NotificacaoUsuarioMapper::toResponse)
                .orElseThrow(NotificacaoNaoEncontradaException::new);
    }
}
