package br.edu.upe.sigep.integration;

import br.edu.upe.sigep.enums.CriterioPriorizacaoRealocacao;
import br.edu.upe.sigep.enums.DiaSemana;
import br.edu.upe.sigep.enums.StatusPresenca;
import br.edu.upe.sigep.event.SessaoConcluidaEvent;
import br.edu.upe.sigep.service.impl.AgendamentoSessaoService;
import br.edu.upe.sigep.service.impl.DataDisponivelRealocacaoService;
import br.edu.upe.sigep.service.impl.NotificacaoUsuarioService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static br.edu.upe.sigep.enums.TipoNotificacao.ALERTA_OITAVA_SESSAO;
import static br.edu.upe.sigep.enums.TipoNotificacao.DATAS_DISPONIVEIS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("integration")
@Import(PostgresIntegracao.class)
class ObserverNotificacoesIT {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transacoes;
    @Autowired private ApplicationEventPublisher eventos;
    @Autowired private AgendamentoSessaoService sessoes;
    @Autowired private DataDisponivelRealocacaoService realocacoes;
    @Autowired private NotificacaoUsuarioService notificacoes;

    private long coordenador;
    private long funcionario;
    private long funcionarioInativo;
    private long especialidade;
    private long profissional;
    private long escala;
    private LocalDate dataVaga;

    @BeforeEach
    void preparar() {
        limpar();
        coordenador = usuario("coordenacao", "COORDENADOR", true);
        funcionario = usuario("recepcao", "FUNCIONARIO", true);
        funcionarioInativo = usuario("inativo", "FUNCIONARIO", false);
        prepararEscala();
    }

    @AfterEach
    void limpar() {
        jdbc.execute("""
                truncate table ocorrencia_notificacao, notificacao_usuario, data_disponivel_realocacao,
                    agendamento_sessao, plano_tratamento, solicitacao_agendamento, escala_atendimento,
                    cota_mensal, paciente, profissional, especialidade, auditoria, usuario
                """);
    }

    @Test
    void publicaSomenteAoAtingirOitoComparecimentosValidosPorPlano() {
        long plano = plano();
        for (int numero = 1; numero <= 6; numero++) {
            sessao(plano, numero, "AGENDADA", "COMPARECEU", dataVaga);
        }
        sessao(plano, 7, "CANCELADA", "COMPARECEU", dataVaga);
        sessao(plano, 8, "AGENDADA", "FALTA_JUSTIFICADA_POR_ATESTADO", dataVaga);
        sessao(plano, 9, "AGENDADA", "FALTA_NAO_JUSTIFICADA", dataVaga);
        sessao(plano, 10, "AGENDADA", "PENDENTE", dataVaga);

        comparecer(sessaoPendente(plano, 11));
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isZero();
        long oitava = sessaoPendente(plano, 12);
        comparecer(oitava);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);
        assertThat(jdbc.queryForList("select distinct plano_id from notificacao_usuario", Long.class))
                .containsExactly(plano);
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);

        assertThatThrownBy(() -> comparecer(oitava)).isInstanceOf(IllegalStateException.class);
        long nona = sessaoPendente(plano, 13);
        long decima = sessaoPendente(plano, 14);
        comparecer(nona);
        comparecer(decima);
        transacoes.executeWithoutResult(tx -> eventos.publishEvent(new SessaoConcluidaEvent(plano, oitava)));
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);

        sessoes.deletarPorId(oitava);
        sessoes.deletarPorId(nona);
        sessoes.deletarPorId(decima);
        comparecer(sessaoPendente(plano, 16));
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);

        long outroPlano = planoComSeteComparecimentos();
        comparecer(sessaoPendente(outroPlano, 15));
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), outroPlano)).isEqualTo(1);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(
                coordenador, coordenador, funcionario, funcionario);
    }

    @Test
    void registraOcorrenciaSemDestinatariosEIgnoraReentregaDepoisDaAtivacao() {
        long plano = planoComSeteComparecimentos();
        long oitava = sessaoPendente(plano, 8);
        jdbc.update("update usuario set ativo = false");
        comparecer(oitava);
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);
        assertThat(presenca(oitava)).isEqualTo("COMPARECEU");
        jdbc.update("update usuario set ativo = true where id = ?", funcionario);
        transacoes.executeWithoutResult(tx -> eventos.publishEvent(new SessaoConcluidaEvent(plano, oitava)));
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).isEmpty();
    }

    @Test
    void serializaDuasPresencasQuePartemDeSeisComparecimentos() throws Exception {
        long plano = plano();
        for (int numero = 1; numero <= 6; numero++) {
            sessao(plano, numero, "AGENDADA", "COMPARECEU", dataVaga);
        }
        long setima = sessaoPendente(plano, 7);
        long oitava = sessaoPendente(plano, 8);

        var transacoesAbertas = new CyclicBarrier(2);
        List<Integer> conexoes = executarEmParalelo(
                () -> naConexaoConcorrente(transacoesAbertas, () -> comparecer(setima)),
                () -> naConexaoConcorrente(transacoesAbertas, () -> comparecer(oitava)));

        assertThat(conexoes).doesNotHaveDuplicates();
        assertThat(jdbc.queryForObject("""
                select count(*) from agendamento_sessao
                where plano_id = ? and status = 'AGENDADA' and status_presenca = 'COMPARECEU'
                """, Integer.class, plano)).isEqualTo(8);
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);
    }

    @Test
    void deduplicaReentregaConcorrenteEmConexoesIndependentes() throws Exception {
        long plano = plano();
        var evento = new SessaoConcluidaEvent(plano, sessaoPendente(plano, 8));

        var transacoesAbertas = new CyclicBarrier(2);
        var conexoes = executarEmParalelo(
                () -> naConexaoConcorrente(transacoesAbertas, () -> eventos.publishEvent(evento)),
                () -> naConexaoConcorrente(transacoesAbertas, () -> eventos.publishEvent(evento)));

        assertThat(conexoes).doesNotHaveDuplicates();
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);
    }

    @Test
    void operacaoDesfeitaEPublicacaoSemTransacaoNaoRegistramOcorrencia() {
        long plano = planoComSeteComparecimentos();
        long oitava = sessaoPendente(plano, 8);
        transacoes.executeWithoutResult(tx -> {
            comparecer(oitava);
            tx.setRollbackOnly();
        });

        eventos.publishEvent(new SessaoConcluidaEvent(plano, oitava));
        assertThat(presenca(oitava)).isEqualTo("PENDENTE");
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isZero();
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).isEmpty();
        assertThatThrownBy(() -> notificacoes.distribuirPorOcorrencia(
                ALERTA_OITAVA_SESSAO, plano, List.of(funcionario), "Mensagem", plano))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void falhaNoSegundoDestinatarioDesfazPresencaPrimeiraNotificacaoEOcorrencia() {
        long plano = planoComSeteComparecimentos();
        long oitava = sessaoPendente(plano, 8);
        jdbc.execute("alter table notificacao_usuario add constraint teste_falha_distribuicao "
                + "check (destinatario_id <> " + funcionario + ")");
        try {
            assertThatThrownBy(() -> comparecer(oitava))
                    .hasStackTraceContaining("teste_falha_distribuicao");
            assertThat(presenca(oitava)).isEqualTo("PENDENTE");
            assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isZero();
            assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).isEmpty();
        } finally {
            jdbc.execute("alter table notificacao_usuario drop constraint teste_falha_distribuicao");
        }

        comparecer(oitava);
        assertThat(presenca(oitava)).isEqualTo("COMPARECEU");
        assertThat(ocorrencias(ALERTA_OITAVA_SESSAO.name(), plano)).isEqualTo(1);
        assertThat(destinatarios(ALERTA_OITAVA_SESSAO.name())).containsExactly(coordenador, funcionario);
    }

    @Test
    void liberaVagasDistintasDoMesmoPlanoEIgnoraVencidasEConsultas() {
        long plano = plano();
        long primeiraSessao = sessaoPendente(plano, 1);
        long segundaSessao = sessaoPendente(plano, 2);
        prepararCota();

        comoFuncionario(() -> sessoes.cancelarSessao(primeiraSessao, "Imprevisto"));
        comoFuncionario(() -> sessoes.cancelarSessao(segundaSessao, "Imprevisto"));
        assertThat(jdbc.queryForObject("select count(*) from data_disponivel_realocacao", Integer.class))
                .isEqualTo(2);
        assertThat(destinatarios(DATAS_DISPONIVEIS.name())).containsExactly(
                coordenador, coordenador, funcionario, funcionario);
        assertThat(jdbc.queryForObject(
                "select count(*) from notificacao_usuario where plano_id is not null", Integer.class)).isZero();
        for (Long chave : jdbc.queryForList("select id from data_disponivel_realocacao", Long.class)) {
            assertThat(ocorrencias(DATAS_DISPONIVEIS.name(), chave)).isEqualTo(1);
        }

        long sessaoVencida = sessao(plano, 3, "CANCELADA", "PENDENTE", LocalDate.now().minusDays(1));
        var vencida = comoFuncionario(() -> realocacoes.disponibilizarVaga(sessaoVencida));
        assertThat(ocorrencias(DATAS_DISPONIVEIS.name(), vencida.getId())).isZero();
        realocacoes.listarDisponiveis();
        realocacoes.sugerirMelhorVaga(CriterioPriorizacaoRealocacao.DATA_MAIS_PROXIMA);
        assertThat(destinatarios(DATAS_DISPONIVEIS.name())).hasSize(4);
    }

    @Test
    void falhaNoAvisoDeVagaDesfazCancelamentoDisponibilidadeEstornoEOcorrencia() {
        long sessao = sessaoPendente(plano(), 1);
        prepararCota();
        jdbc.execute("""
                alter table notificacao_usuario add constraint teste_falha_aviso
                check (tipo_notificacao <> 'DATAS_DISPONIVEIS')
                """);
        try {
            assertThatThrownBy(() -> comoFuncionario(() -> sessoes.cancelarSessao(sessao, "Imprevisto")))
                    .hasStackTraceContaining("teste_falha_aviso");
            assertThat(jdbc.queryForObject(
                    "select status from agendamento_sessao where id = ?", String.class, sessao)).isEqualTo("AGENDADA");
            assertThat(jdbc.queryForObject("select quantidade_cota_limite from cota_mensal", Integer.class))
                    .isEqualTo(20);
            assertThat(jdbc.queryForObject("select count(*) from data_disponivel_realocacao", Integer.class))
                    .isZero();
            assertThat(jdbc.queryForObject("select count(*) from ocorrencia_notificacao", Integer.class))
                    .isZero();
        } finally {
            jdbc.execute("alter table notificacao_usuario drop constraint teste_falha_aviso");
        }
    }

    @Test
    void duasTentativasConcorrentesLiberamUmaUnicaVaga() throws Exception {
        long origem = sessao(plano(), 1, "CANCELADA", "PENDENTE", dataVaga);
        Callable<Boolean> tentar = () -> {
            try {
                comoFuncionario(() -> realocacoes.disponibilizarVaga(origem));
                return true;
            } catch (IllegalStateException erro) {
                assertThat(erro).hasMessageContaining("Já existe uma disponibilidade");
                return false;
            }
        };

        assertThat(executarEmParalelo(tentar, tentar)).containsExactlyInAnyOrder(true, false);
        assertThat(jdbc.queryForObject("select count(*) from data_disponivel_realocacao", Integer.class))
                .isEqualTo(1);
        long vaga = jdbc.queryForObject("select id from data_disponivel_realocacao", Long.class);
        assertThat(ocorrencias(DATAS_DISPONIVEIS.name(), vaga)).isEqualTo(1);
        assertThat(destinatarios(DATAS_DISPONIVEIS.name())).containsExactly(coordenador, funcionario);
    }

    @Test
    void migraRegistroLegadoDaV5ConservandoClassificacaoEMotivo() {
        String schema = "legado_observer_" + UUID.randomUUID().toString().replace("-", "");
        var migracoes = Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema)
                .locations("classpath:db/migration");
        migracoes.target("5").load().migrate();
        long legada = transacoes.execute(tx -> {
            jdbc.execute("set local search_path to " + schema);
            coordenador = usuario("coordenacao", "COORDENADOR", true);
            funcionario = usuario("recepcao", "FUNCIONARIO", true);
            prepararEscala();
            long id = sessao(plano(), 1, "CANCELADA_ABSENTEISMO", "PENDENTE", dataVaga);
            jdbc.update("update agendamento_sessao set cancelado_em = timestamp '2026-01-01 10:00:00' where id = ?", id);
            return id;
        });

        assertThat(migracoes.target("6").load().migrate().migrationsExecuted).isEqualTo(1);
        String tabela = schema + ".agendamento_sessao";
        assertThat(jdbc.queryForMap("select status, motivo_cancelamento, cancelado_em, "
                + "cancelada_por_absenteismo_legado from " + tabela + " where id = ?", legada))
                .containsEntry("status", "CANCELADA")
                .containsEntry("cancelada_por_absenteismo_legado", true)
                .containsEntry("motivo_cancelamento", null)
                .containsEntry("cancelado_em", java.sql.Timestamp.valueOf("2026-01-01 10:00:00"));
        assertThatThrownBy(() -> jdbc.update("update " + tabela + " set status = 'INVALIDA' where id = ?", legada))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(migracoes.target("7").load().migrate().migrationsExecuted).isEqualTo(1);
        migracoes.load().validate();
        jdbc.execute("drop schema " + schema + " cascade");
    }

    private void prepararEscala() {
        dataVaga = LocalDate.now().plusDays(10);
        especialidade = inserir("""
                insert into especialidade (nome, descricao, ativo)
                values ('Especialidade teste', 'Descrição fictícia', true) returning id
                """);
        profissional = inserir("""
                insert into profissional (nome, conselho, registro_conselho, ativo, especialidade_id, criado_em)
                values ('Profissional teste', 'Conselho', '123', true, ?, now()) returning id
                """, especialidade);
        escala = inserir("""
                insert into escala_atendimento (grupo, dia_semana, vigencia_inicio, vigencia_fim,
                    pacientes_por_turno, ativo, profissional_id, especialidade_id)
                values ('GRUPO_A', ?, ?, ?, 50, true, ?, ?) returning id
                """, DiaSemana.fromLocalDate(dataVaga).ordinal(), dataVaga.minusMonths(1),
                dataVaga.plusMonths(1), profissional, especialidade);
    }

    private long usuario(String email, String perfil, boolean ativo) {
        return inserir("""
                insert into usuario (nome, email, senha_hash, perfil, ativo, criado_em)
                values (?, ?, 'hash-ficticio', ?, ?, now()) returning id
                """, email, email + "@sigep.example", perfil, ativo);
    }

    private void prepararCota() {
        jdbc.update("""
                insert into cota_mensal (mes_referencia, ano_referencia, quantidade_cota_limite,
                    especialidade_id, profissional_id, cadastrado_por)
                values (?, ?, 20, ?, ?, ?)
                """, dataVaga.getMonthValue(), dataVaga.getYear(), especialidade, profissional, funcionario);
    }

    private long plano() {
        String digitos = UUID.randomUUID().toString().chars()
                .mapToObj(c -> Integer.toString(c % 10)).reduce("", String::concat);
        long paciente = inserir("""
                insert into paciente (nome_completo, cpf, cartao_sus, data_nascimento, telefone, endereco,
                    ubs_origem, ativo, criado_em)
                values ('Paciente teste', ?, ?, date '2000-01-01', '0000000000', 'Endereço fictício',
                    'UBS teste', true, now()) returning id
                """, digitos.substring(0, 11), digitos.substring(11, 26));
        long solicitacao = inserir("""
                insert into solicitacao_agendamento (grupo, data_agendamento_inicial, status_solicitacao,
                    criado_em, paciente_id, especialidade_id, cadastrado_por)
                values ('GRUPO_A', ?, 'APROVADA', now(), ?, ?, ?) returning id
                """, dataVaga, paciente, especialidade, funcionario);
        return inserir("""
                insert into plano_tratamento (status_plano, criado_em, solicitacao_id, aprovado_por)
                values ('ATIVO', now(), ?, ?) returning id
                """, solicitacao, coordenador);
    }

    private long planoComSeteComparecimentos() {
        long plano = plano();
        for (int numero = 1; numero <= 7; numero++) {
            sessao(plano, numero, "AGENDADA", "COMPARECEU", dataVaga);
        }
        return plano;
    }

    private long sessaoPendente(long plano, int numero) {
        return sessao(plano, numero, "AGENDADA", "PENDENTE", dataVaga);
    }

    private long sessao(long plano, int numero, String status, String presenca, LocalDate data) {
        return inserir("""
                insert into agendamento_sessao (plano_id, escala_atendimento_id, numero_sessao,
                    status, status_presenca, data_agendada, criado_em)
                values (?, ?, ?, ?, ?, ?, now()) returning id
                """, plano, escala, numero, status, presenca, data);
    }

    private long inserir(String sql, Object... parametros) {
        return jdbc.queryForObject(sql, Long.class, parametros);
    }

    private int ocorrencias(String tipo, long chave) {
        return jdbc.queryForObject("""
                select count(*) from ocorrencia_notificacao where tipo_notificacao = ? and chave_ocorrencia = ?
                """, Integer.class, tipo, chave);
    }

    private List<Long> destinatarios(String tipo) {
        return jdbc.queryForList("""
                select destinatario_id from notificacao_usuario where tipo_notificacao = ? order by destinatario_id
                """, Long.class, tipo);
    }

    private String presenca(long sessao) {
        return jdbc.queryForObject("select status_presenca from agendamento_sessao where id = ?", String.class, sessao);
    }

    private void comparecer(long sessao) {
        comoFuncionario(() -> sessoes.registrarPresenca(sessao, StatusPresenca.COMPARECEU));
    }

    private <T> T comoFuncionario(Supplier<T> operacao) {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "recepcao@sigep.example", null, List.of()));
        SecurityContextHolder.setContext(contexto);
        try {
            return operacao.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private int naConexaoConcorrente(CyclicBarrier transacoesAbertas, Runnable operacao) {
        return transacoes.execute(tx -> {
            jdbc.execute("set local lock_timeout = '5s'");
            int pid = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
            try {
                transacoesAbertas.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException erro) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Teste concorrente interrompido.", erro);
            } catch (java.util.concurrent.BrokenBarrierException | java.util.concurrent.TimeoutException erro) {
                throw new IllegalStateException("As duas transações de teste devem estar abertas.", erro);
            }
            operacao.run();
            return pid;
        });
    }

    static <T> List<T> executarEmParalelo(Callable<T> primeira, Callable<T> segunda) throws Exception {
        var prontas = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> iniciarJuntas(prontas, primeira));
            var b = executor.submit(() -> iniciarJuntas(prontas, segunda));
            try {
                return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            } finally {
                a.cancel(true);
                b.cancel(true);
            }
        }
    }

    private static <T> T iniciarJuntas(CountDownLatch prontas, Callable<T> operacao) throws Exception {
        prontas.countDown();
        if (!prontas.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("As duas operações de teste devem iniciar juntas.");
        }
        return operacao.call();
    }
}
