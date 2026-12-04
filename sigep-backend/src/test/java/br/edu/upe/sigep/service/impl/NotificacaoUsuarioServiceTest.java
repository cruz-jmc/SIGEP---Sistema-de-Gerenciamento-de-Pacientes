package br.edu.upe.sigep.service.impl;

import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.entity.NotificacaoUsuario;
import br.edu.upe.sigep.entity.PlanoTratamento;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.TipoNotificacao;
import br.edu.upe.sigep.exception.NotificacaoNaoEncontradaException;
import br.edu.upe.sigep.repository.NotificacaoUsuarioRepository;
import br.edu.upe.sigep.repository.PlanoTratamentoRepository;
import br.edu.upe.sigep.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static br.edu.upe.sigep.enums.TipoNotificacao.DATAS_DISPONIVEIS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificacaoUsuarioServiceTest {

    private static final long DESTINATARIO_ID = 4L;
    private static final long PLANO_ID = 12L;
    private static final long NOTIFICACAO_ID = 25L;
    private static final String MENSAGEM = "Há datas disponíveis.";
    private static final LocalDateTime CRIADA_EM = LocalDateTime.of(2026, 12, 2, 9, 0);
    private static final LocalDateTime PRIMEIRA_LEITURA = CRIADA_EM.plusHours(1);

    @Mock
    private NotificacaoUsuarioRepository notificacoes;
    @Mock
    private UsuarioRepository usuarios;
    @Mock
    private PlanoTratamentoRepository planos;
    @InjectMocks
    private NotificacaoUsuarioService service;

    @Test
    void distribuiUmaVezPorDestinatarioDaOcorrencia() {
        when(notificacoes.registrarOcorrencia(DATAS_DISPONIVEIS.name(), 90L)).thenReturn(1);
        when(usuarios.findById(DESTINATARIO_ID)).thenReturn(Optional.of(destinatario()));

        service.distribuirPorOcorrencia(DATAS_DISPONIVEIS, 90L,
                List.of(DESTINATARIO_ID, DESTINATARIO_ID), MENSAGEM, null);

        var ordem = inOrder(notificacoes, usuarios);
        ordem.verify(notificacoes).registrarOcorrencia(DATAS_DISPONIVEIS.name(), 90L);
        ordem.verify(usuarios).findById(DESTINATARIO_ID);
        ordem.verify(notificacoes).save(any(NotificacaoUsuario.class));
        ordem.verifyNoMoreInteractions();
    }

    @Test
    void encerraDistribuicaoDeOcorrenciaJaRegistrada() {
        service.distribuirPorOcorrencia(DATAS_DISPONIVEIS, 90L, List.of(DESTINATARIO_ID), MENSAGEM, null);

        verify(notificacoes).registrarOcorrencia(DATAS_DISPONIVEIS.name(), 90L);
        verifyNoInteractions(usuarios, planos);
    }

    @Test
    void criaSemPlanoNemAutenticacaoComEstadoInicialDeLeitura() {
        var destinatario = destinatario();
        when(usuarios.findById(DESTINATARIO_ID)).thenReturn(Optional.of(destinatario));
        var antes = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        service.criar(DESTINATARIO_ID, DATAS_DISPONIVEIS, MENSAGEM, null);

        var salva = ArgumentCaptor.forClass(NotificacaoUsuario.class);
        verify(notificacoes).save(salva.capture());
        assertThat(salva.getValue().getDestinatario()).isSameAs(destinatario);
        assertThat(salva.getValue().getTipo()).isEqualTo(DATAS_DISPONIVEIS);
        assertThat(salva.getValue().getMensagem()).isEqualTo(MENSAGEM);
        assertThat(salva.getValue().isLida()).isFalse();
        assertThat(salva.getValue().getLidoEm()).isNull();
        assertThat(salva.getValue().getPlano()).isNull();
        assertThat(salva.getValue().getCriadaEm()).isBetween(antes, LocalDateTime.now());
        assertThat(salva.getValue().getCriadaEm().getNano() % 1_000).isZero();
        verifyNoInteractions(planos);
    }

    @Test
    void criaComPlanoExistente() {
        var plano = plano();
        when(usuarios.findById(DESTINATARIO_ID)).thenReturn(Optional.of(destinatario()));
        when(planos.findById(PLANO_ID)).thenReturn(Optional.of(plano));

        service.criar(DESTINATARIO_ID, DATAS_DISPONIVEIS, MENSAGEM, PLANO_ID);

        var salva = ArgumentCaptor.forClass(NotificacaoUsuario.class);
        verify(notificacoes).save(salva.capture());
        assertThat(salva.getValue().getPlano()).isSameAs(plano);
    }

    @Test
    void rejeitaDestinatarioNulo() {
        assertCriacaoInvalida(null, DATAS_DISPONIVEIS, MENSAGEM, "O destinatário é obrigatório.");
    }

    @Test
    void rejeitaTipoNulo() {
        assertCriacaoInvalida(DESTINATARIO_ID, null, MENSAGEM, "O tipo da notificação é obrigatório.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void rejeitaMensagemEmBranco(String mensagem) {
        assertCriacaoInvalida(DESTINATARIO_ID, DATAS_DISPONIVEIS, mensagem,
                "A mensagem da notificação é obrigatória.");
    }

    @Test
    void rejeitaDestinatarioInexistente() {
        when(usuarios.findById(DESTINATARIO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.criar(DESTINATARIO_ID, DATAS_DISPONIVEIS, MENSAGEM, PLANO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Destinatário não encontrado.");
        verifyNoInteractions(planos, notificacoes);
    }

    @Test
    void rejeitaPlanoInformadoInexistente() {
        when(usuarios.findById(DESTINATARIO_ID)).thenReturn(Optional.of(destinatario()));
        when(planos.findById(PLANO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.criar(DESTINATARIO_ID, DATAS_DISPONIVEIS, MENSAGEM, PLANO_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Plano de tratamento não encontrado.");
        verifyNoInteractions(notificacoes);
    }

    @Test
    void usaConsultaOrdenadaDoDestinatarioEMapeiaOsOitoCampos() {
        var maisRecente = notificacaoLida(NOTIFICACAO_ID + 1);
        maisRecente.setPlano(plano());
        var anterior = notificacaoLida(NOTIFICACAO_ID);
        anterior.setLida(false);
        anterior.setLidoEm(null);
        when(notificacoes.findByDestinatarioIdOrderByCriadaEmDescIdDesc(DESTINATARIO_ID))
                .thenReturn(List.of(maisRecente, anterior));

        assertThat(service.listarPorDestinatario(DESTINATARIO_ID)).containsExactly(
                new NotificacaoUsuarioResponseDTO(NOTIFICACAO_ID + 1, DATAS_DISPONIVEIS,
                        MENSAGEM, true, CRIADA_EM, PRIMEIRA_LEITURA, DESTINATARIO_ID, PLANO_ID),
                new NotificacaoUsuarioResponseDTO(NOTIFICACAO_ID, DATAS_DISPONIVEIS,
                        MENSAGEM, false, CRIADA_EM, null, DESTINATARIO_ID, null));
        verify(notificacoes).findByDestinatarioIdOrderByCriadaEmDescIdDesc(DESTINATARIO_ID);
    }

    @Test
    void retornaListaVaziaQuandoDestinatarioNaoTemNotificacoes() {
        when(notificacoes.findByDestinatarioIdOrderByCriadaEmDescIdDesc(DESTINATARIO_ID))
                .thenReturn(List.of());

        assertThat(service.listarPorDestinatario(DESTINATARIO_ID)).isEmpty();
    }

    @Test
    void atualizaAntesDeConsultarEUsaOHorarioRetornadoPeloRepository() {
        var antes = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        when(notificacoes.marcarComoLidaSeNaoLida(
                eq(NOTIFICACAO_ID), eq(DESTINATARIO_ID), any(LocalDateTime.class))).thenReturn(1);
        when(notificacoes.findByIdAndDestinatarioId(NOTIFICACAO_ID, DESTINATARIO_ID))
                .thenReturn(Optional.of(notificacaoLida(NOTIFICACAO_ID)));

        var resposta = service.marcarComoLida(NOTIFICACAO_ID, DESTINATARIO_ID);

        var horario = ArgumentCaptor.forClass(LocalDateTime.class);
        var ordem = inOrder(notificacoes);
        ordem.verify(notificacoes).marcarComoLidaSeNaoLida(
                eq(NOTIFICACAO_ID), eq(DESTINATARIO_ID), horario.capture());
        ordem.verify(notificacoes).findByIdAndDestinatarioId(NOTIFICACAO_ID, DESTINATARIO_ID);
        assertThat(horario.getValue()).isBetween(antes, LocalDateTime.now());
        assertThat(horario.getValue().getNano() % 1_000).isZero();
        assertThat(resposta.lida()).isTrue();
        assertThat(resposta.lidoEm()).isEqualTo(PRIMEIRA_LEITURA);
    }

    @Test
    void preservaPrimeiraLeituraQuandoAtualizacaoNaoAfetaLinhas() {
        when(notificacoes.marcarComoLidaSeNaoLida(
                eq(NOTIFICACAO_ID), eq(DESTINATARIO_ID), any(LocalDateTime.class))).thenReturn(1, 0);
        when(notificacoes.findByIdAndDestinatarioId(NOTIFICACAO_ID, DESTINATARIO_ID))
                .thenReturn(Optional.of(notificacaoLida(NOTIFICACAO_ID)));

        var primeira = service.marcarComoLida(NOTIFICACAO_ID, DESTINATARIO_ID);
        var repetida = service.marcarComoLida(NOTIFICACAO_ID, DESTINATARIO_ID);

        assertThat(repetida).isEqualTo(primeira);
        assertThat(repetida.lidoEm()).isEqualTo(PRIMEIRA_LEITURA);
    }

    @ParameterizedTest
    @ValueSource(longs = {NOTIFICACAO_ID, 99L})
    void aplicaMesmoErroQuandoBuscaDoDestinatarioNaoEncontraONumero(Long id) {
        when(notificacoes.findByIdAndDestinatarioId(id, DESTINATARIO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.marcarComoLida(id, DESTINATARIO_ID))
                .isInstanceOf(NotificacaoNaoEncontradaException.class)
                .hasMessage("Notificação não encontrada.");
        verify(notificacoes).marcarComoLidaSeNaoLida(eq(id), eq(DESTINATARIO_ID), any(LocalDateTime.class));
    }

    private void assertCriacaoInvalida(Long destinatarioId, TipoNotificacao tipo, String mensagem,
                                       String erro) {
        assertThatThrownBy(() -> service.criar(destinatarioId, tipo, mensagem, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(erro);
        verifyNoInteractions(notificacoes, usuarios, planos);
    }

    private Usuario destinatario() {
        var usuario = new Usuario();
        usuario.setId(DESTINATARIO_ID);
        return usuario;
    }

    private PlanoTratamento plano() {
        var plano = new PlanoTratamento();
        plano.setId(PLANO_ID);
        return plano;
    }

    private NotificacaoUsuario notificacaoLida(long id) {
        return new NotificacaoUsuario(id, DATAS_DISPONIVEIS, MENSAGEM, true, CRIADA_EM,
                PRIMEIRA_LEITURA, destinatario(), null, null);
    }
}
