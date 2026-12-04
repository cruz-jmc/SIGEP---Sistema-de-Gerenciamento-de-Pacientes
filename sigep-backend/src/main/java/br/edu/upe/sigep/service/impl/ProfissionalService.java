package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.Especialidade;
import br.edu.upe.sigep.entity.Profissional;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.repository.EspecialidadeRepository;
import br.edu.upe.sigep.repository.ProfissionalRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('COORDENADOR','FUNCIONARIO')")
@RequiredArgsConstructor
public class ProfissionalService {
    private final ProfissionalRepository profissionalRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final br.edu.upe.sigep.service.UsuarioAutenticadoResolver autenticado;

    @Transactional
    public Profissional cadastrar(Profissional profissional) {
        validar(profissional);
        if (profissional.getId() != null) {
            throw new IllegalArgumentException("O ID não deve ser informado no cadastro.");
        }
        if (profissionalRepository.existsByConselhoAndRegistroConselho(profissional.getConselho(), profissional.getRegistroConselho())) {
            throw new IllegalArgumentException("Registro do conselho já cadastrado.");
        }
        profissional.setEspecialidade(resolverEspecialidade(profissional.getEspecialidade()));
        profissional.setAtivo(true);
        profissional.setCriadoEm(LocalDateTime.now());
        profissional.setCadastradoPor(autenticado.resolver());
        return profissionalRepository.save(profissional);
    }

    @Transactional(readOnly = true)
    public List<Profissional> listar() {
        return profissionalRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Profissional> listarAtivos() {
        return profissionalRepository.findByAtivoTrue();
    }

    @Transactional(readOnly = true)
    public Optional<Profissional> buscarPorId(Long id) {
        return profissionalRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Profissional> buscarPorRegistroConselho(String registro) {
        return profissionalRepository.findByRegistroConselho(registro);
    }

    @Transactional
    public Profissional atualizar(Profissional profissional) {
        if (profissional == null || profissional.getId() == null) {
            throw new IllegalArgumentException("Profissional não encontrado.");
        }
        Profissional existente = profissionalRepository.findById(profissional.getId())
                .orElseThrow(() -> new IllegalArgumentException("Profissional não encontrado."));
        validar(profissional);
        if (profissionalRepository.existsByConselhoAndRegistroConselhoAndIdNot(profissional.getConselho(), profissional.getRegistroConselho(), profissional.getId())) {
            throw new IllegalArgumentException("Registro do conselho já cadastrado.");
        }
        if (!existente.getEspecialidade().getId().equals(profissional.getEspecialidade().getId())
                && profissionalRepository.temVinculos(existente.getId(), false)) {
            throw new IllegalStateException("A especialidade histórica do profissional deve ser preservada.");
        }
        existente.setEspecialidade(resolverEspecialidade(profissional.getEspecialidade()));
        existente.setNome(profissional.getNome());
        existente.setConselho(profissional.getConselho());
        existente.setRegistroConselho(profissional.getRegistroConselho());
        return profissionalRepository.save(existente);
    }

    @Transactional
    public Profissional alterarAtivo(Long id, boolean ativo) {
        Profissional profissional = profissionalRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Profissional não encontrado."));
        if (!ativo && profissionalRepository.temVinculos(id, true)) throw new IllegalStateException("Profissional possui vínculo ativo.");
        profissional.setAtivo(ativo);
        return profissionalRepository.save(profissional);
    }

    private void validar(Profissional p) {
        if (p == null || vazio(p.getNome()) || vazio(p.getConselho()) || vazio(p.getRegistroConselho())) {
            throw new IllegalArgumentException("Dados obrigatórios do profissional não informados.");
        }
        if (p.getEspecialidade() == null || p.getEspecialidade().getId() == null) {
            throw new IllegalArgumentException("A especialidade do profissional é obrigatória.");
        }
        p.setConselho(p.getConselho().strip().toUpperCase(java.util.Locale.ROOT));
        p.setRegistroConselho(p.getRegistroConselho().strip().toUpperCase(java.util.Locale.ROOT));
        validarTamanho(p.getNome(), 200, "Nome");
        validarTamanho(p.getConselho(), 200, "Conselho");
        validarTamanho(p.getRegistroConselho(), 50, "RegistroConselho");
    }

    private Especialidade resolverEspecialidade(Especialidade informada) {
        Especialidade especialidade = especialidadeRepository.findById(informada.getId())
                .orElseThrow(() -> new IllegalArgumentException("Especialidade não encontrada."));
        if (!especialidade.isAtivo()) {
            throw new IllegalArgumentException("Não é possível vincular profissional a uma especialidade inativa.");
        }
        return especialidade;
    }

    private void validarTamanho(String valor, int limite, String campo) {
        if (valor.length() > limite) throw new IllegalArgumentException(campo + " excede o limite de " + limite + " caracteres.");
    }

    private boolean vazio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }
}