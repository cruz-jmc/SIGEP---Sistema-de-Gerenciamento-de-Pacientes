package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.chain.agendamento.ValidadorAgendamentoChain;
import br.edu.upe.sigep.dto.request.RealocacaoRequestDTO;
import br.edu.upe.sigep.entity.AgendamentoSessao;
import br.edu.upe.sigep.entity.DataDisponivelRealocacao;
import br.edu.upe.sigep.entity.EscalaAtendimento;
import br.edu.upe.sigep.entity.Especialidade;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.entity.Profissional;
import br.edu.upe.sigep.enums.StatusDataDisponivel;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.enums.StatusSessao;
import br.edu.upe.sigep.mapper.DataDisponivelRealocacaoMapper;
import br.edu.upe.sigep.repository.AgendamentoSessaoRepository;
import br.edu.upe.sigep.repository.DataDisponivelRealocacaoRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.strategy.realocacao.PriorizacaoRealocacaoContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataDisponivelRealocacaoServiceTest {

    @Mock private DataDisponivelRealocacaoRepository vagas;
    @Mock private AgendamentoSessaoRepository sessoes;
    @Mock private UsuarioRepository usuarios;
    @Mock private DataDisponivelRealocacaoMapper mapper;
    @Mock private PriorizacaoRealocacaoContext priorizacao;
    @Mock private CotaMensalService cotas;
    @Mock private ValidadorAgendamentoChain validador;
    @Mock private ApplicationEventPublisher eventos;
    @InjectMocks private DataDisponivelRealocacaoService service;

    @Test
    void consumirVagaNaoPublicaNemAlteraComparecimentoDoDestino() {
        var profissional = new Profissional();
        profissional.setId(1L);
        var especialidade = new Especialidade();
        especialidade.setId(2L);
        var escala = new EscalaAtendimento();
        escala.setId(3L);
        escala.setProfissional(profissional);
        escala.setEspecialidade(especialidade);
        var plano = new PlanoTratamento();
        plano.setId(4L);
        var destino = new AgendamentoSessao();
        destino.setId(5L);
        destino.setPlanoTratamento(plano);
        destino.setEscalaAtendimento(escala);
        destino.setNumeroSessao((short) 7);
        destino.setStatus(StatusSessao.AGENDADA);
        destino.setStatusPresenca(StatusPresenca.COMPARECEU);
        var dataDisponivel = LocalDate.now().plusDays(5);
        var vaga = new DataDisponivelRealocacao();
        vaga.setId(6L);
        vaga.setStatus(StatusDataDisponivel.DISPONIVEL);
        vaga.setDataDisponivel(dataDisponivel);
        vaga.setEscalaAtendimento(escala);

        when(sessoes.findByIdForUpdate(5L)).thenReturn(Optional.of(destino));
        when(vagas.buscarPorIdComLock(6L)).thenReturn(Optional.of(vaga));
        var pedido = new RealocacaoRequestDTO();
        pedido.setAgendamentoDestinoId(5L);

        service.realocar(6L, pedido);

        var ordem = inOrder(sessoes, vagas, cotas);
        ordem.verify(sessoes).findByIdForUpdate(5L);
        ordem.verify(vagas).buscarPorIdComLock(6L);
        ordem.verify(cotas).decrementarCota(1L, 2L, dataDisponivel);
        ordem.verify(sessoes).save(destino);
        ordem.verify(vagas).save(vaga);
        assertThat(destino.getStatusPresenca()).isEqualTo(StatusPresenca.COMPARECEU);
        assertThat(destino.getDataAgendada()).isEqualTo(dataDisponivel);
        assertThat(vaga.getStatus()).isEqualTo(StatusDataDisponivel.REALOCADA);
        verifyNoInteractions(eventos);
    }
}
