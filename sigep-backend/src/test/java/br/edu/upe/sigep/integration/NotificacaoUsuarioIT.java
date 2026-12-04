package br.edu.upe.sigep.integration;

import br.edu.upe.sigep.dto.response.NotificacaoUsuarioResponseDTO;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import static br.edu.upe.sigep.enums.TipoNotificacao.DATAS_DISPONIVEIS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Import(PostgresIntegracao.class)
class NotificacaoUsuarioIT {

    private static final String EMAIL_DESTINATARIO = "proprietario-notificacao@sigep.example";
    private static final String EMAIL_TERCEIRO = "outro-notificacao@sigep.example";
    private static final String SENHA_TESTE = "senha-ficticia";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private PasswordEncoder encoder;
    @Autowired private NotificacaoUsuarioService notificacoes;
    @Autowired private TransactionTemplate transacoes;

    @Autowired private br.edu.upe.sigep.repository.UsuarioRepository usuarios;

    private <T> T como(long id,java.util.function.Supplier<T> acao) {
        var principal=new br.edu.upe.sigep.service.UsuarioAutenticado(usuarios.findById(id).orElseThrow());
        var anterior=org.springframework.security.core.context.SecurityContextHolder.getContext();
        var contexto=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(principal,null,principal.getAuthorities()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(contexto);
        try{return acao.get();}finally{org.springframework.security.core.context.SecurityContextHolder.setContext(anterior);}
    }

    private long destinatario;
    private long outroUsuario;

    @BeforeEach
    void preparar() {
        destinatario = usuario(EMAIL_DESTINATARIO);
        outroUsuario = usuario(EMAIL_TERCEIRO);
    }

    @AfterEach
    void limpar() {
        jdbc.update("delete from notificacao_usuario where destinatario_id in (?, ?)", destinatario, outroUsuario);
        jdbc.update("delete from usuario where id in (?, ?)", destinatario, outroUsuario);
    }

    @Test
    void listaSomenteAsPropriasNotificacoesPorDataEId() throws Exception {
        prepararNotificacoesParaOrdenacao();

        mvc.perform(get("/api/notificacoes").session(autenticar(EMAIL_DESTINATARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].mensagem").value("Segunda"))
                .andExpect(jsonPath("$[0].lida").value(false))
                .andExpect(jsonPath("$[0].destinatarioId").value(destinatario))
                .andExpect(jsonPath("$[1].mensagem").value("Primeira"))
                .andExpect(jsonPath("$[2].mensagem").value("Mais antiga"));
    }

    @Test
    void consultaPersistidaOrdenaPorDataEIdEIsolaDestinatarios() {
        prepararNotificacoesParaOrdenacao();

        org.assertj.core.api.Assertions.assertThatThrownBy(()->como(outroUsuario,()->notificacoes.listarPorDestinatario(destinatario)))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        var proprias = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario));
        assertThat(proprias).extracting(NotificacaoUsuarioResponseDTO::mensagem)
                .containsExactly("Segunda", "Primeira", "Mais antiga");
        assertThat(proprias).allMatch(notificacao -> !notificacao.lida() && notificacao.lidoEm() == null);
        assertThat(como(outroUsuario,()->notificacoes.listarPorDestinatario(outroUsuario)))
                .extracting(NotificacaoUsuarioResponseDTO::mensagem).containsExactly("De outro usuário");
    }

    @Test
    void soProprietarioComCsrfMarcaComoLidaEPreservaPrimeiraData() throws Exception {
        notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Vaga", null);
        long id = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst().id();

        var sessao = autenticar(EMAIL_DESTINATARIO);
        mvc.perform(patch("/api/notificacoes/{id}/lida", id).session(sessao))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/notificacoes/{id}/lida", id).session(autenticar(EMAIL_TERCEIRO)).with(obterCsrf()))
                .andExpect(status().isNotFound());
        assertThat(como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst().lida()).isFalse();

        mvc.perform(patch("/api/notificacoes/{id}/lida", id).session(sessao).with(obterCsrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lida").value(true));
        var primeiro = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst().lidoEm();
        assertThat(primeiro).isNotNull();
        assertThat(como(destinatario,()->notificacoes.marcarComoLida(id, destinatario)).lidoEm()).isEqualTo(primeiro);
    }

    @Test
    void marcacoesConcorrentesPreservamADataGravadaPelaPrimeira() throws Exception {
        notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Vaga", null);
        long id = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst().id();

        var leituras = ObserverNotificacoesIT.executarEmParalelo(
                () -> marcarEmTransacao(id), () -> marcarEmTransacao(id));

        assertThat(leituras).extracting(Leitura::conexao).doesNotHaveDuplicates();
        var primeiraData = leituras.getFirst().notificacao().lidoEm();
        assertThat(primeiraData).isNotNull();
        assertThat(leituras.getLast().notificacao().lidoEm()).isEqualTo(primeiraData);
        var persistida = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst();
        assertThat(persistida.lida()).isTrue();
        assertThat(persistida.lidoEm()).isEqualTo(primeiraData);
    }

    @Test
    void desfazCriacaoAoReverterTransacao() {
        transacoes.executeWithoutResult(tx -> {
            notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Vaga", null);
            assertThat(como(destinatario,()->notificacoes.listarPorDestinatario(destinatario))).hasSize(1);
            tx.setRollbackOnly();
        });
        assertThat(como(destinatario,()->notificacoes.listarPorDestinatario(destinatario))).isEmpty();
    }

    @Test
    void exclusaoExigePropriedadeECsrfEMantemControleDeReentrega() throws Exception {
        var chave = -destinatario;
        try {
            Runnable emitir = () -> transacoes.executeWithoutResult(tx -> notificacoes.distribuirPorOcorrencia(
                    DATAS_DISPONIVEIS,chave,java.util.List.of(destinatario),"Vaga",null));
            emitir.run();
            long id = como(destinatario,()->notificacoes.listarPorDestinatario(destinatario)).getFirst().id();
            var sessao = autenticar(EMAIL_DESTINATARIO);
            var rota = "/api/notificacoes/{id}";
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(rota,id).session(sessao))
                    .andExpect(status().isForbidden());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(rota,id)
                    .session(autenticar(EMAIL_TERCEIRO)).with(obterCsrf())).andExpect(status().isNotFound());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(rota,id)
                    .session(sessao).with(obterCsrf())).andExpect(status().isNoContent());
            emitir.run();
            assertThat(como(destinatario,()->notificacoes.listarPorDestinatario(destinatario))).isEmpty();
        } finally {
            jdbc.update("delete from ocorrencia_notificacao where tipo_notificacao=? and chave_ocorrencia=?",DATAS_DISPONIVEIS.name(),chave);
        }
    }

    private Leitura marcarEmTransacao(long id) {
        return transacoes.execute(tx -> new Leitura(
                jdbc.queryForObject("select pg_backend_pid()", Integer.class),
                como(destinatario,()->notificacoes.marcarComoLida(id, destinatario))));
    }

    private void prepararNotificacoesParaOrdenacao() {
        notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Primeira", null);
        notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Segunda", null);
        notificacoes.criar(destinatario, DATAS_DISPONIVEIS, "Mais antiga", null);
        notificacoes.criar(outroUsuario, DATAS_DISPONIVEIS, "De outro usuário", null);
        jdbc.update("""
                update notificacao_usuario
                set criado_em = case when mensagem = 'Mais antiga'
                    then timestamp '2026-01-01 08:00:00' else timestamp '2026-01-02 08:00:00' end
                where destinatario_id = ?
                """, destinatario);
    }

    private long usuario(String email) {
        return jdbc.queryForObject("""
                insert into usuario (nome, email, senha_hash, perfil, ativo, criado_em)
                values ('Usuário teste', ?, ?, 'FUNCIONARIO', true, now()) returning id
                """, Long.class, email, encoder.encode(SENHA_TESTE));
    }

    private MockHttpSession autenticar(String email) throws Exception {
        var sessao = mvc.perform(post("/api/auth/login").with(obterCsrf())
                        .contentType(APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", SENHA_TESTE))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
        assertThat(sessao).isInstanceOf(MockHttpSession.class);
        return (MockHttpSession) sessao;
    }

    private RequestPostProcessor obterCsrf() throws Exception {
        var resposta = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk()).andReturn().getResponse();
        var cookie = resposta.getCookie("XSRF-TOKEN");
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

    private record Leitura(int conexao, NotificacaoUsuarioResponseDTO notificacao) {
    }
}
