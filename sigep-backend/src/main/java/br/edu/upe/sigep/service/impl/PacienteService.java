package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.Paciente;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import br.edu.upe.sigep.repository.PacienteRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.upe.sigep.validation.DocumentosPaciente;
import java.util.List;
import java.util.Optional;

@Service
@org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('COORDENADOR','FUNCIONARIO')")
@RequiredArgsConstructor
public class PacienteService {
    private final PacienteRepository pacienteRepository;
    private final UsuarioAutenticadoResolver usuarioAutenticadoResolver;

    @Transactional
    public Paciente cadastrar(Paciente paciente) {
        validar(paciente);
        if (paciente.getId() != null) throw new IllegalArgumentException("O ID não deve ser informado no cadastro.");
        if (pacienteRepository.existsByCpf(paciente.getCpf())) throw new IllegalArgumentException("CPF já cadastrado.");
        if (pacienteRepository.existsByCartaoSus(paciente.getCartaoSus())) throw new IllegalArgumentException("Cartão SUS já cadastrado.");
        paciente.setAtivo(true);
        paciente.setCadastradoPor(usuarioAutenticadoResolver.resolver());
        return pacienteRepository.save(paciente);
    }

    @Transactional(readOnly = true)
    public List<Paciente> listar() { return pacienteRepository.findAll(); }
    @Transactional(readOnly = true)
    public List<Paciente> listarAtivos() { return pacienteRepository.findByAtivoTrue(); }
    @Transactional(readOnly = true)
    public Optional<Paciente> buscarPorId(Long id) { return pacienteRepository.findById(id); }
    @Transactional(readOnly = true)
    public Optional<Paciente> buscarPorCpf(String cpf) { return pacienteRepository.findByCpf(DocumentosPaciente.cpf(cpf)); }

    @Transactional
    public Paciente atualizar(Paciente paciente) {
        if (paciente == null || paciente.getId() == null) throw new IllegalArgumentException("Paciente não encontrado.");
        Paciente existente = pacienteRepository.findById(paciente.getId())
                .orElseThrow(() -> new IllegalArgumentException("Paciente não encontrado."));
        validar(paciente);
        if (pacienteRepository.existsByCpfAndIdNot(paciente.getCpf(), paciente.getId())) throw new IllegalArgumentException("CPF já cadastrado.");
        if (pacienteRepository.existsByCartaoSusAndIdNot(paciente.getCartaoSus(), paciente.getId())) throw new IllegalArgumentException("Cartão SUS já cadastrado.");
        existente.setNomeCompleto(paciente.getNomeCompleto());
        existente.setCpf(paciente.getCpf());
        existente.setDataNascimento(paciente.getDataNascimento());
        existente.setCartaoSus(paciente.getCartaoSus());
        existente.setTelefone(paciente.getTelefone());
        existente.setEndereco(paciente.getEndereco());
        existente.setUbsOrigem(paciente.getUbsOrigem());
        return pacienteRepository.save(existente);
    }

    @Transactional
    public Paciente inativar(Long id) {
        Paciente paciente = pacienteRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Paciente não encontrado."));
        if (pacienteRepository.temVinculoAtivo(id)) throw new IllegalStateException("Paciente possui vínculo ativo.");
        paciente.setAtivo(false);
        return pacienteRepository.save(paciente);
    }

    @Transactional
    public void reativar(Long id) {
        Paciente paciente = pacienteRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Paciente não encontrado"));
        if (pacienteRepository.existsByCpfAndIdNot(paciente.getCpf(), id)) {
            throw new IllegalArgumentException("CPF já cadastrado para outro paciente.");
        }
        if (pacienteRepository.existsByCartaoSusAndIdNot(paciente.getCartaoSus(), id)) {
            throw new IllegalArgumentException("Cartão SUS já cadastrado para outro paciente.");
        }
        paciente.setAtivo(true);
        pacienteRepository.save(paciente);
    }




    private void validar(Paciente p) {
        if (p == null || vazio(p.getNomeCompleto()) || vazio(p.getCpf()) || p.getDataNascimento() == null || vazio(p.getCartaoSus())
                || vazio(p.getTelefone()) || vazio(p.getEndereco()) || vazio(p.getUbsOrigem())) throw new IllegalArgumentException("Dados obrigatórios do paciente não informados.");
        validarTamanho(p.getNomeCompleto(), 200, "NomeCompleto");
        p.setCpf(DocumentosPaciente.cpf(p.getCpf()));
        p.setCartaoSus(DocumentosPaciente.cns(p.getCartaoSus()));
        validarTamanho(p.getTelefone(), 20, "Telefone");
        validarTamanho(p.getEndereco(), 300, "Endereco");
        validarTamanho(p.getUbsOrigem(), 200, "UbsOrigem");
    }
    private void validarTamanho(String valor, int limite, String campo) {
        if (valor.length() > limite) throw new IllegalArgumentException(campo + " excede o limite de " + limite + " caracteres.");
    }

    private boolean vazio(String valor) { return valor == null || valor.trim().isEmpty(); }
}
