package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.entity.Paciente;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.repository.PacienteRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.UsuarioAutenticadoResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PacienteServiceTest {
    @Mock PacienteRepository pacientes;
    @Mock UsuarioRepository usuarios;
    @Mock UsuarioAutenticadoResolver autenticado;
    @InjectMocks PacienteService service;
    private Usuario usuario;

    @BeforeEach void setup() { usuario = new Usuario(); usuario.setId(7L); }

    @Test void cadastraPacienteValidoComoAtivo() {
        Paciente p = paciente();
        when(autenticado.resolver()).thenReturn(usuario);
        when(pacientes.save(p)).thenReturn(p);
        Paciente salvo = service.cadastrar(p);
        assertThat(salvo.isAtivo()).isTrue();
        assertThat(salvo.getCadastradoPor()).isSameAs(usuario);
    }

    @Test void rejeitaCpfDuplicado() {
        when(pacientes.existsByCpf("52998224725")).thenReturn(true);
        assertThatThrownBy(() -> service.cadastrar(paciente())).hasMessage("CPF já cadastrado.");
        verify(pacientes, never()).save(any());
    }

    @Test void rejeitaSusDuplicado() {
        when(pacientes.existsByCartaoSus("700000000000005")).thenReturn(true);
        assertThatThrownBy(() -> service.cadastrar(paciente())).hasMessage("Cartão SUS já cadastrado.");
    }

    @Test void atualizaSomenteDadosDoPacienteExistente() {
        Paciente existente = paciente(); existente.setId(1L);
        Paciente entrada = paciente(); entrada.setId(1L); entrada.setNomeCompleto("Novo Nome");
        when(pacientes.findById(1L)).thenReturn(Optional.of(existente));
        when(pacientes.save(existente)).thenReturn(existente);
        assertThat(service.atualizar(entrada).getNomeCompleto()).isEqualTo("Novo Nome");
    }

    @Test void inativaEReativaPaciente() {
        Paciente p = paciente(); p.setId(1L);
        when(pacientes.findById(1L)).thenReturn(Optional.of(p));
        service.inativar(1L); assertThat(p.isAtivo()).isFalse();
        service.reativar(1L); assertThat(p.isAtivo()).isTrue();
    }

    @Test void rejeitaAtualizacaoEReativacaoInexistentes() {
        when(pacientes.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.atualizar(pacienteComId(1L))).hasMessage("Paciente não encontrado.");
        assertThatThrownBy(() -> service.reativar(1L)).isInstanceOf(jakarta.persistence.EntityNotFoundException.class);
    }

    @Test void rejeitaReativacaoComCpfDeOutroPaciente() {
        Paciente p = pacienteComId(1L);
        when(pacientes.findById(1L)).thenReturn(Optional.of(p));
        when(pacientes.existsByCpfAndIdNot(p.getCpf(), 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.reativar(1L))
                .hasMessage("CPF já cadastrado para outro paciente.");
        verify(pacientes, never()).save(any());
    }

    @Test void rejeitaReativacaoComSusDeOutroPaciente() {
        Paciente p = pacienteComId(1L);
        when(pacientes.findById(1L)).thenReturn(Optional.of(p));
        when(pacientes.existsByCartaoSusAndIdNot(p.getCartaoSus(), 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.reativar(1L))
                .hasMessage("Cartão SUS já cadastrado para outro paciente.");
        verify(pacientes, never()).save(any());
    }

    private Paciente pacienteComId(Long id) { Paciente p = paciente(); p.setId(id); return p; }
    private Paciente paciente() {
        Paciente p = new Paciente(); p.setNomeCompleto("Maria"); p.setCpf("52998224725");
        p.setCartaoSus("700000000000005"); p.setDataNascimento(LocalDate.of(1990, 1, 1));
        p.setTelefone("81999999999"); p.setEndereco("Rua A"); p.setUbsOrigem("UBS A"); return p;
    }
}
