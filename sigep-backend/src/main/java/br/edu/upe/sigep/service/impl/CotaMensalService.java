package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.request.CotaMensalRequestDTO;
import br.edu.upe.sigep.dto.response.CotaMensalResponseDTO;
import br.edu.upe.sigep.entity.CotaMensal;
import br.edu.upe.sigep.entity.Especialidade;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.enums.PerfilUsuario;
import br.edu.upe.sigep.enums.TipoNotificacao;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.mapper.CotaMensalMapper;
import br.edu.upe.sigep.repository.CotaMensalRepository;
import br.edu.upe.sigep.repository.EspecialidadeRepository;
import br.edu.upe.sigep.repository.ProfissionalRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CotaMensalService {

    private final CotaMensalRepository cotaMensalRepository;
    private final NotificacaoUsuarioService notificacoes;
    private final EspecialidadeRepository especialidadeRepository;
    private final UsuarioRepository usuarioRepository;
    private final CotaMensalMapper mapper;

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    public CotaMensalResponseDTO cadastrar(CotaMensalRequestDTO dto) {
        validarMes(dto.getMesReferencia());

        Especialidade especialidade = especialidadeRepository.findById(dto.getEspecialidadeId())
                .orElseThrow(() -> new EntityNotFoundException("Especialidade não encontrada."));
        if (!especialidade.isAtivo()) throw new IllegalStateException("Especialidade inativa.");
        Usuario usuarioLogado = obterUsuarioAutenticado();
        CotaMensal novaCota = mapper.toEntity(dto, null, especialidade, usuarioLogado);
        return mapper.toResponseDTO(cotaMensalRepository.save(novaCota));
    }

    @Transactional(readOnly = true)
    public List<CotaMensalResponseDTO> consultar(Long profissionalId, Long especialidadeId, Short mesReferencia, Short anoReferencia) {
        if (mesReferencia != null) {
            validarMes(mesReferencia);
        }
        return cotaMensalRepository.consultarPorFiltros(profissionalId, especialidadeId, mesReferencia, anoReferencia)
                .stream()
                .map(mapper::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public CotaMensalResponseDTO buscarPorId(Long id) {
        CotaMensal cota = cotaMensalRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Cota mensal não encontrada com ID: " + id));
        return mapper.toResponseDTO(cota);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('COORDENADOR')")
    public CotaMensalResponseDTO atualizar(Long id, CotaMensalRequestDTO dto) {
        validarMes(dto.getMesReferencia());

        CotaMensal cota = cotaMensalRepository.bloquear(id).orElseThrow(EntityNotFoundException::new);
        if (!cota.getEspecialidade().getId().equals(dto.getEspecialidadeId())
                || !cota.getMesReferencia().equals(dto.getMesReferencia())
                || !cota.getAnoReferencia().equals(dto.getAnoReferencia())
                || cota.getConsumo() > dto.getQtdCotaLimite()) {
            throw new IllegalStateException("Competência imutável ou limite inferior ao consumo.");
        }
        cota.setQtdCotaLimite(dto.getQtdCotaLimite());
        verificarAlertas(cota);

        return mapper.toResponseDTO(cotaMensalRepository.save(cota));
    }

    @Transactional(readOnly = true)
    public boolean temCotaDisponivel(Long profissionalId, Long especialidadeId, LocalDate data) {
        return temCotaDisponivel(especialidadeId, data);
    }

    @Transactional(readOnly = true)
    public boolean temCotaDisponivel(Long especialidadeId, LocalDate data) {
        return cotaMensalRepository.findByEspecialidadeIdAndMesReferenciaAndAnoReferencia(
                especialidadeId, (short)data.getMonthValue(), (short)data.getYear())
                .map(c -> c.getConsumo() < c.getQtdCotaLimite()).orElse(false);
    }

    @Transactional
    public void reservar(AgendamentoSessao sessao, Long especialidadeId, LocalDate data) {
        CotaMensal cota = cotaMensalRepository.bloquearCompetencia(especialidadeId,
                (short)data.getMonthValue(), (short)data.getYear())
                .orElseThrow(() -> new IllegalStateException("Cota mensal não configurada."));
        if (cota.getId().equals(sessao.getCotaReservadaId())) return;
        if (cota.getConsumo() >= cota.getQtdCotaLimite()) throw new IllegalStateException("Cota esgotada.");
        estornar(sessao);
        cota.setConsumo(cota.getConsumo() + 1);
        sessao.setCotaReservadaId(cota.getId());
        verificarAlertas(cota);
    }

    private void verificarAlertas(CotaMensal cota) {
        if (cota.getQtdCotaLimite() == 0 || (long)cota.getConsumo()*100 < (long)cota.getQtdCotaLimite()*80) return;
        var coordenadores = usuarioRepository.buscarIdsAtivosPorPerfis(List.of(PerfilUsuario.COORDENADOR));
        notificacoes.distribuirPorOcorrencia(TipoNotificacao.COTA_OITENTA, cota.getId(), coordenadores,
                "Consumo da cota mensal atingiu 80%.", null);
        if (cota.getConsumo() == cota.getQtdCotaLimite()) {
            notificacoes.distribuirPorOcorrencia(TipoNotificacao.COTA_ESGOTADA, cota.getId(), coordenadores,
                    "Cota mensal esgotada.", null);
        }
    }

    @Transactional
    public void estornar(AgendamentoSessao sessao) {
        if (sessao.getCotaReservadaId() == null) return;
        CotaMensal cota = cotaMensalRepository.bloquear(sessao.getCotaReservadaId()).orElseThrow();
        if (cota.getConsumo() <= 0) throw new IllegalStateException("Reserva inconsistente.");
        cota.setConsumo(cota.getConsumo()-1);
        sessao.setCotaReservadaId(null);
    }

    private void validarMes(short mes) {
        if (mes < 1 || mes > 12) {
            throw new IllegalArgumentException("O mês de referência deve estar entre 1 e 12.");
        }
    }

    private Usuario obterUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new IllegalStateException("Usuário não autenticado.");
        }
        return usuarioRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new EntityNotFoundException("Usuário autenticado não encontrado: " + auth.getName()));
    }
}