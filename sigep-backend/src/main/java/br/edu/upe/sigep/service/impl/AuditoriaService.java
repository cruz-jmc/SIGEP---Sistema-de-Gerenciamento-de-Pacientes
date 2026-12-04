package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.AcaoAuditoria;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.UsuarioAutenticado;
import br.edu.upe.sigep.entity.Auditoria;
import br.edu.upe.sigep.repository.AuditoriaRepository;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Propagation;

import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditoriaService {
    private final AuditoriaRepository auditoriaRepository;
    private final UsuarioRepository usuarioRepository;
    private final JsonMapper jsonMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(
            String tabelaNome,
            Long registroId,
            AcaoAuditoria acao,
            Map<String, Object> dadosAnteriores,
            Map<String, Object> dadosNovos) {

        Usuario autor = obterUsuarioAutenticado();

        Auditoria auditoria = new Auditoria();

        auditoria.setUsuario(autor);
        auditoria.setTabelaNome(tabelaNome);
        auditoria.setRegistroId(registroId);
        auditoria.setAcao(acao.name());
        auditoria.setDadosAnteriores(
                serializar(dadosAnteriores)
        );
        auditoria.setDadosNovos(
                serializar(dadosNovos)
        );
        auditoria.setCriadoEm(LocalDateTime.now());

        auditoriaRepository.save(auditoria);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional(readOnly = true)
    public List<Auditoria> listarPorUsuario(Long usuarioId) {
        return auditoriaRepository.findByUsuarioIdOrderByCriadoEmDesc(usuarioId);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional(readOnly = true)
    public List<Auditoria> listarPorTabela(String tabelaNome) {
        return auditoriaRepository.findByTabelaNomeOrderByCriadoEmDesc(tabelaNome);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional(readOnly = true)
    public List<Auditoria> listarPorRegistro(Long registroId) {
        return auditoriaRepository.findByRegistroIdOrderByCriadoEmDesc(registroId);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    @Transactional(readOnly = true)
    public List<Auditoria> listarCronologicamente() {
        return auditoriaRepository.findAllByOrderByCriadoEmAsc();
    }

    private Usuario obterUsuarioAutenticado() {

        Authentication autenticacao =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (autenticacao == null
                || !autenticacao.isAuthenticated()
                || !(autenticacao.getPrincipal()
                instanceof UsuarioAutenticado principal)) {

            throw new AccessDeniedException(
                    "Não foi possível identificar o autor da operação."
            );
        }

        return usuarioRepository.findById(principal.id())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new AccessDeniedException(
                        "Usuário autenticado não encontrado ou inativo."
                ));
    }

    private String serializar(Map<String, Object> dados) {

        if (dados == null) {
            return null;
        }

        return jsonMapper.writeValueAsString(dados);
    }

}
