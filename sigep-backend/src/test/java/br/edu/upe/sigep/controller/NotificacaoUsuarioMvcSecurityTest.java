package br.edu.upe.sigep.controller;

import br.edu.upe.sigep.config.PasswordConfig;
import br.edu.upe.sigep.config.SecurityConfig;
import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.entity.Usuario;
import br.edu.upe.sigep.enums.PerfilUsuario;
import br.edu.upe.sigep.exception.NotificacaoNaoEncontradaException;
import br.edu.upe.sigep.repository.UsuarioRepository;
import br.edu.upe.sigep.service.UsuarioDetailsService;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static br.edu.upe.sigep.enums.PerfilUsuario.COORDENADOR;
import static br.edu.upe.sigep.enums.PerfilUsuario.FUNCIONARIO;
import static br.edu.upe.sigep.enums.TipoNotificacao.DATAS_DISPONIVEIS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({NotificacaoUsuarioController.class, CsrfController.class})
@Import({
        NotificacaoUsuarioMvcSecurityTest.HabilitarSeguranca.class,
        SecurityConfig.class, PasswordConfig.class, UsuarioDetailsService.class
})
class NotificacaoUsuarioMvcSecurityTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebSecurity
    static class HabilitarSeguranca {
    }

    private static final String ROTA = "/api/notificacoes";
    private static final String SENHA = "senha-ficticia";
    private static final long NOTIFICACAO_PROPRIA = 25L;
    private static final long NOTIFICACAO_DE_TERCEIRO = 26L;
    private static final long NOTIFICACAO_INEXISTENTE = 99L;
    private static final long OUTRO_DESTINATARIO = 100L;
    private static final LocalDateTime CRIADA_EM = LocalDateTime.of(2026, 12, 2, 9, 0);
    private static final LocalDateTime LIDO_EM = CRIADA_EM.plusHours(1);
    private static final String ERRO_NAO_ENCONTRADA = """
            {"erro":"Notificação não encontrada."}
            """;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder encoder;
    @MockitoBean
    private UsuarioRepository usuarios;
    @MockitoBean
    private NotificacaoUsuarioService notificacoes;

    @ParameterizedTest
    @EnumSource(PerfilUsuario.class)
    void listaUsandoIdDaSessaoESerializaSomenteOsOitoCampos(PerfilUsuario perfil) throws Exception {
        var usuario = configurarUsuario(perfil);
        var sessao = autenticar(usuario);
        when(notificacoes.listarPorDestinatario(usuario.getId()))
                .thenReturn(List.of(resposta(usuario.getId(), null)));

        mvc.perform(get(ROTA).session(sessao).param("destinatarioId", String.valueOf(OUTRO_DESTINATARIO)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{
                          "id":25, "tipo":"DATAS_DISPONIVEIS", "mensagem":"Há datas disponíveis.",
                          "lida":false, "criadaEm":"2026-12-02T09:00:00", "lidoEm":null,
                          "destinatarioId":%d, "planoId":null
                        }]
                        """.formatted(usuario.getId()), JsonCompareMode.STRICT));
        verify(notificacoes).listarPorDestinatario(usuario.getId());
    }

    @Test
    void retornaListaVaziaComStatus200() throws Exception {
        var usuario = configurarUsuario(FUNCIONARIO);
        when(notificacoes.listarPorDestinatario(usuario.getId())).thenReturn(List.of());

        mvc.perform(get(ROTA).session(autenticar(usuario)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @EnumSource(PerfilUsuario.class)
    void permitePatchSemCorpoComCsrfEUsaIdDaSessao(PerfilUsuario perfil) throws Exception {
        var usuario = configurarUsuario(perfil);
        var sessao = autenticar(usuario);
        when(notificacoes.marcarComoLida(NOTIFICACAO_PROPRIA, usuario.getId()))
                .thenReturn(resposta(usuario.getId(), LIDO_EM));

        mvc.perform(patch(ROTA + "/{id}/lida", NOTIFICACAO_PROPRIA)
                        .session(sessao).with(obterCsrf())
                        .param("destinatarioId", String.valueOf(OUTRO_DESTINATARIO)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "id":25, "tipo":"DATAS_DISPONIVEIS", "mensagem":"Há datas disponíveis.",
                          "lida":true, "criadaEm":"2026-12-02T09:00:00",
                          "lidoEm":"2026-12-02T10:00:00", "destinatarioId":%d, "planoId":null
                        }
                        """.formatted(usuario.getId()), JsonCompareMode.STRICT));
        verify(notificacoes).marcarComoLida(NOTIFICACAO_PROPRIA, usuario.getId());
    }

    @ParameterizedTest
    @EnumSource(PerfilUsuario.class)
    void retornaMesmo404ParaNotificacaoDeTerceiroOuInexistente(PerfilUsuario perfil) throws Exception {
        var usuario = configurarUsuario(perfil);
        var sessao = autenticar(usuario);
        for (long id : List.of(NOTIFICACAO_DE_TERCEIRO, NOTIFICACAO_INEXISTENTE)) {
            when(notificacoes.marcarComoLida(id, usuario.getId()))
                    .thenThrow(new NotificacaoNaoEncontradaException());

            mvc.perform(patch(ROTA + "/{id}/lida", id).session(sessao).with(obterCsrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(content().json(ERRO_NAO_ENCONTRADA, JsonCompareMode.STRICT));
            verify(notificacoes).marcarComoLida(id, usuario.getId());
        }
    }

    @Test
    void bloqueiaGetEPatchAnonimos() throws Exception {
        mvc.perform(get(ROTA))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
        mvc.perform(patch(ROTA + "/{id}/lida", NOTIFICACAO_PROPRIA).with(obterCsrf()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
        verifyNoInteractions(notificacoes);
    }

    @ParameterizedTest
    @EnumSource(PerfilUsuario.class)
    void bloqueiaPatchAutenticadoSemCsrf(PerfilUsuario perfil) throws Exception {
        var sessao = autenticar(configurarUsuario(perfil));

        mvc.perform(patch(ROTA + "/{id}/lida", NOTIFICACAO_PROPRIA).session(sessao))
                .andExpect(status().isForbidden());
        verifyNoInteractions(notificacoes);
    }

    @ParameterizedTest
    @MethodSource("metodosBloqueados")
    void bloqueiaMetodosSemEndpointMesmoComCsrfValido(HttpMethod metodo) throws Exception {
        var sessao = autenticar(configurarUsuario(COORDENADOR));
        var caminho = metodo == HttpMethod.POST ? ROTA : ROTA + "/" + NOTIFICACAO_PROPRIA;

        mvc.perform(request(metodo, caminho).session(sessao).with(obterCsrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(notificacoes);
    }

    @Test
    void rejeitaSessaoComRevisaoDeCredenciaisDesatualizada() throws Exception {
        var usuario = configurarUsuario(FUNCIONARIO);
        var sessao = autenticar(usuario);
        usuario.setRevisaoCredenciais(usuario.getRevisaoCredenciais() + 1);

        mvc.perform(get(ROTA).session(sessao))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
        assertThat(sessao.isInvalid()).isTrue();
        verifyNoInteractions(notificacoes);
    }

    @Test
    void rejeitaPrincipalIncompativelMesmoComPerfilPermitido() throws Exception {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "principal-incompatível", null, AuthorityUtils.createAuthorityList("ROLE_FUNCIONARIO")));
        var sessao = new MockHttpSession();
        sessao.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);

        mvc.perform(get(ROTA).session(sessao)).andExpect(status().isForbidden());
        verifyNoInteractions(notificacoes);
    }

    private static Stream<HttpMethod> metodosBloqueados() {
        return Stream.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE);
    }

    private Usuario configurarUsuario(PerfilUsuario perfil) {
        var usuario = new Usuario();
        usuario.setId(perfil == COORDENADOR ? 4L : 8L);
        usuario.setEmail("pessoa@sigep.example");
        usuario.setPerfil(perfil);
        usuario.setAtivo(true);
        usuario.setSenhaHash(encoder.encode(SENHA));
        when(usuarios.buscarPorEmailNormalizado(usuario.getEmail())).thenReturn(Optional.of(usuario));
        when(usuarios.findById(usuario.getId())).thenReturn(Optional.of(usuario));
        return usuario;
    }

    private MockHttpSession autenticar(Usuario usuario) throws Exception {
        var sessao = mvc.perform(post("/api/auth/login").with(obterCsrf())
                        .contentType(APPLICATION_FORM_URLENCODED)
                        .param("email", usuario.getEmail())
                        .param("password", SENHA))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/"))
                .andReturn().getRequest().getSession(false);
        assertThat(sessao).isInstanceOf(MockHttpSession.class);
        return (MockHttpSession) sessao;
    }

    private RequestPostProcessor obterCsrf() throws Exception {
        var resposta = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk()).andReturn().getResponse();
        Cookie cookie = resposta.getCookie("XSRF-TOKEN");
        var json = JsonPath.parse(resposta.getContentAsString());
        String cabecalho = json.read("$.headerName");
        String token = json.read("$.token");
        assertThat(cookie).isNotNull();
        return requisicao -> {
            requisicao.setCookies(cookie);
            requisicao.addHeader(cabecalho, token);
            return requisicao;
        };
    }

    private NotificacaoUsuarioResponseDTO resposta(Long destinatarioId, LocalDateTime lidoEm) {
        return new NotificacaoUsuarioResponseDTO(NOTIFICACAO_PROPRIA, DATAS_DISPONIVEIS,
                "Há datas disponíveis.", lidoEm != null, CRIADA_EM, lidoEm, destinatarioId, null);
    }
}
