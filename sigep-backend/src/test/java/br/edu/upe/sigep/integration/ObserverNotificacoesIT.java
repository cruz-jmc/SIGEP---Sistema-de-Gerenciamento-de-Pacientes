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
                    cota_mensal, paciente, profissional, especialidade, auditoria, usuario,
                    atestado, pendencia_tratamento, decisao_solicitacao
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

        assertThat(jdbc.queryForObject("select status_plano from plano_tratamento where id=?",String.class,plano))
                .isEqualTo("CONCLUIDO");
        assertThatThrownBy(() -> comparecer(sessaoPendente(plano,16))).isInstanceOf(IllegalStateException.class);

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
            prepararEscala(true);
            long id = sessao(plano(true), 1, "CANCELADA_ABSENTEISMO", "PENDENTE", dataVaga);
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
        assertThatThrownBy(() -> migracoes.target("8").load().migrate())
                .hasStackTraceContaining("conciliação");
        assertThat(jdbc.queryForObject("select count(*) from " + tabela, Integer.class)).isOne();
        jdbc.execute("drop schema " + schema + " cascade");
    }

    @Autowired private br.edu.upe.sigep.service.impl.CotaMensalService cotas;
    @Autowired private br.edu.upe.sigep.repository.AgendamentoSessaoRepository agendamentos;

    @Test
    void ultimaUnidadeDaCotaTemUnicoVencedorEEstornoIdempotente() throws Exception {
        prepararCota();
        jdbc.update("update cota_mensal set quantidade_cota_limite=1");
        long primeira = sessaoPendente(plano(), 1);
        long segunda = sessaoPendente(plano(), 1);
        assertThat(executarEmParalelo(() -> tentarReserva(primeira), () -> tentarReserva(segunda)))
                .containsExactlyInAnyOrder(true, false);
        assertThat(jdbc.queryForObject("select consumo from cota_mensal", Integer.class)).isOne();
        long vencedora = jdbc.queryForObject("select id from agendamento_sessao where cota_reservada_id is not null", Long.class);
        transacoes.executeWithoutResult(tx -> {
            var sessao = agendamentos.findByIdForUpdate(vencedora).orElseThrow();
            cotas.reservar(sessao, especialidade, dataVaga);
            cotas.estornar(sessao);
            cotas.estornar(sessao);
        });
        assertThat(jdbc.queryForObject("select consumo from cota_mensal", Integer.class)).isZero();
        assertThat(destinatarios("COTA_ESGOTADA")).containsExactly(coordenador);
    }

    private boolean tentarReserva(long id) {
        try {
            transacoes.executeWithoutResult(tx -> cotas.reservar(agendamentos.findByIdForUpdate(id).orElseThrow(),
                    especialidade, dataVaga));
            return true;
        } catch (IllegalStateException ex) {
            if (!"Cota esgotada.".equals(ex.getMessage())) throw ex;
            return false;
        }
    }

    @Autowired private br.edu.upe.sigep.service.impl.SolicitacaoAgendamentoService solicitacoes;

    @Test
    void previaNaoReservaEAprovacaoGeraDezDatasPorCompetencia() {
        long planoFixture = plano();
        long pedido = jdbc.queryForObject("select solicitacao_id from plano_tratamento where id=?",Long.class,planoFixture);
        jdbc.update("delete from plano_tratamento where id=?",planoFixture);
        jdbc.update("update solicitacao_agendamento set status_solicitacao='PENDENTE',grupo=null where id=?",pedido);
        jdbc.update("update especialidade set limite_complementares=2 where id=?",especialidade);
        jdbc.update("update escala_atendimento set vigencia_fim=? where id=?",dataVaga.plusDays(160),escala);
        jdbc.update("""
                insert into escala_atendimento(grupo,dia_semana,vigencia_inicio,vigencia_fim,pacientes_por_turno,ativo,
                    profissional_id,especialidade_id,turno,hora_inicio,hora_fim)
                select grupo,d,vigencia_inicio,vigencia_fim,pacientes_por_turno,true,profissional_id,especialidade_id,
                    turno,hora_inicio,hora_fim from escala_atendimento cross join generate_series(0,6) d
                    where id=? and d<>dia_semana
                """,escala);
        var datas = br.edu.upe.sigep.service.impl.PreviaAgendamento.datasPadrao(dataVaga);
        for (var mes : datas.stream().map(java.time.YearMonth::from).distinct().toList()) {
            jdbc.update("insert into cota_mensal(mes_referencia,ano_referencia,quantidade_cota_limite,especialidade_id,cadastrado_por) values(?,?,10,?,?)",
                    mes.getMonthValue(),mes.getYear(),especialidade,coordenador);
        }
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("coordenacao@sigep.example",null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_COORDENADOR")));
        SecurityContextHolder.setContext(contexto);
        try {
            var previa=solicitacoes.previa(pedido,null);
            assertThat(previa.datas()).hasSize(10).allMatch(d -> d.conflito()==null);
            assertThat(jdbc.queryForObject("select sum(consumo) from cota_mensal",Integer.class)).isZero();
            solicitacoes.aprovarSolicitacao(pedido,null);
            assertThat(jdbc.queryForList("select data_agendada from agendamento_sessao order by numero_sessao",LocalDate.class)).isEqualTo(datas);
            assertThat(jdbc.queryForObject("select sum(consumo) from cota_mensal",Integer.class)).isEqualTo(10);
            assertThat(jdbc.queryForObject("select limite_complementares from plano_tratamento",Integer.class)).isEqualTo(2);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Autowired private br.edu.upe.sigep.service.impl.FrequenciaPlano frequencia;

    @Test
    void prazoDeAtestadoETerminoPorDuasFaltasSaoReexecutaveis() {
        long plano=plano();
        long primeira=sessao(plano,1,"AGENDADA","PENDENTE",LocalDate.now().minusDays(40));
        long segunda=sessao(plano,2,"AGENDADA","PENDENTE",LocalDate.now().minusDays(25));
        comoFuncionario(() -> sessoes.registrarPresenca(primeira,StatusPresenca.FALTA_NAO_JUSTIFICADA));
        comoFuncionario(() -> sessoes.registrarPresenca(segunda,StatusPresenca.FALTA_NAO_JUSTIFICADA));
        frequencia.processarPrazo(plano);
        frequencia.processarPrazo(plano);
        assertThat(jdbc.queryForObject("select status_plano from plano_tratamento where id=?",String.class,plano))
                .isEqualTo("CANCELADO_ABSENTEISMO");
        assertThat(jdbc.queryForObject("select count(*) from auditoria where acao='CANCELADO_ABSENTEISMO'",Integer.class)).isOne();
        frequencia.atestado(primeira,LocalDate.now().minusDays(35),"Recebido","Registro retroativo",funcionario);
        assertThat(presenca(primeira)).isEqualTo("FALTA_JUSTIFICADA_POR_ATESTADO");
        assertThat(jdbc.queryForObject("select status_plano from plano_tratamento where id=?",String.class,plano))
                .isEqualTo("CANCELADO_ABSENTEISMO");
    }

    @Test
    void realocacaoNaMesmaCompetenciaPreservaReservaELiberaPosicaoAnterior() {
        dataVaga=LocalDate.now().plusMonths(1).withDayOfMonth(5);
        jdbc.update("update escala_atendimento set dia_semana=?, vigencia_fim=? where id=?",
                DiaSemana.fromLocalDate(dataVaga).ordinal(),dataVaga.plusMonths(2),escala);
        prepararCota();
        long origem=sessao(plano(),1,"CANCELADA","PENDENTE",dataVaga);
        var vaga=comoFuncionario(() -> realocacoes.disponibilizarVaga(origem));
        long destino=sessao(plano(),1,"AGENDADA","PENDENTE",dataVaga.plusDays(7));
        transacoes.executeWithoutResult(tx -> cotas.reservar(agendamentos.findByIdForUpdate(destino).orElseThrow(),especialidade,dataVaga.plusDays(7)));
        var pedido=new br.edu.upe.sigep.dto.request.RealocacaoRequestDTO();
        pedido.setAgendamentoDestinoId(destino);
        comoFuncionario(() -> realocacoes.realocar(vaga.getId(),pedido));
        assertThat(jdbc.queryForObject("select consumo from cota_mensal",Integer.class)).isOne();
        assertThat(jdbc.queryForObject("select data_agendada from agendamento_sessao where id=?",LocalDate.class,destino)).isEqualTo(dataVaga);
        assertThat(jdbc.queryForObject("select data_disponivel from data_disponivel_realocacao where status='DISPONIVEL'",LocalDate.class)).isEqualTo(dataVaga.plusDays(7));
        assertThatThrownBy(() -> comoFuncionario(() -> realocacoes.realocar(vaga.getId(),pedido))).isInstanceOf(IllegalStateException.class);
    }

    @Autowired private br.edu.upe.sigep.service.impl.RelatoriosService relatorios;

    @Test
    void matrizRespeitaCalendarioEPeriodoOriginalDasSolicitacoes() {
        long plano=plano();
        jdbc.update("update escala_atendimento set vigencia_inicio='2023-01-01',vigencia_fim='2024-12-31' where id=?",escala);
        jdbc.update("update solicitacao_agendamento set criado_em='2024-02-29',revisado_em='2024-03-03'");
        var fevereiro = new br.edu.upe.sigep.service.impl.RelatoriosService.Filtro(2024,2,especialidade,profissional,null);
        var relatorioVazio=comoFuncionario(() -> relatorios.frequencia(fevereiro));
        assertThat(relatorioVazio.totais()).containsEntry("percentual_presenca",null);
        assertThat(relatorioVazio.matriz()).hasSize(29);
        for(var mes:List.of(java.time.YearMonth.of(2023,2),java.time.YearMonth.of(2024,4),java.time.YearMonth.of(2024,5))) {
            var filtro=new br.edu.upe.sigep.service.impl.RelatoriosService.Filtro(mes.getYear(),mes.getMonthValue(),especialidade,profissional,null);
            assertThat(comoFuncionario(() -> relatorios.frequencia(filtro)).matriz()).hasSize(mes.lengthOfMonth());
        }
        LocalDate dia=LocalDate.of(2024,2,29);
        sessao(plano,1,"AGENDADA","COMPARECEU",dia);
        sessao(plano,2,"AGENDADA","FALTA_NAO_JUSTIFICADA",dia);
        sessao(plano,3,"AGENDADA","PENDENTE",dia);
        var frequencia=comoFuncionario(() -> relatorios.frequencia(fevereiro));
        assertThat(frequencia.totais()).containsEntry("percentual_presenca",new java.math.BigDecimal("50.00"));
        assertThat(comoFuncionario(() -> relatorios.agenda(fevereiro))).hasSize(3);
        var todas=new br.edu.upe.sigep.service.impl.RelatoriosService.Filtro(2024,2,null,null,null);
        assertThat(comoFuncionario(() -> relatorios.solicitacoes(todas,null,null))).containsEntry("aprovadas",1L);
        assertThatThrownBy(() -> comoFuncionario(() -> relatorios.solicitacoes(todas,funcionarioInativo,null)))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    void correcaoSemSaldoMantemFaltaAteResolucaoAtomica() {
        long plano=plano();
        LocalDate data=LocalDate.now().minusDays(1);
        long id=sessao(plano,1,"AGENDADA","FALTA_NAO_JUSTIFICADA",data);
        frequencia.corrigir(id,StatusPresenca.COMPARECEU,"Lista conferida",funcionario);
        assertThat(presenca(id)).isEqualTo("FALTA_NAO_JUSTIFICADA");
        long pendencia=jdbc.queryForObject("select id from pendencia_tratamento where sessao_id=?",Long.class,id);
        jdbc.update("""
            insert into cota_mensal(especialidade_id,mes_referencia,ano_referencia,quantidade_cota_limite,cadastrado_por)
            values(?,?,?,?,?)
            """,especialidade,data.getMonthValue(),data.getYear(),1,coordenador);
        var contexto=SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("coordenacao@sigep.example",null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_COORDENADOR")));
        SecurityContextHolder.setContext(contexto);
        try {
            assertThat(frequencia.pendencias()).hasSize(1);
            frequencia.resolverPendencia(pendencia,null,"Saldo regularizado",coordenador);
            assertThat(presenca(id)).isEqualTo("COMPARECEU");
            assertThat(frequencia.pendencias()).isEmpty();
            assertThat(jdbc.queryForObject("select consumo from cota_mensal",Integer.class)).isOne();
            assertThatThrownBy(()->frequencia.resolverPendencia(pendencia,null,"Duplicada",coordenador)).isInstanceOf(IllegalStateException.class);
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test
    void correcaoDeDecimaPresencaInvalidaConclusaoSemReabrirPlano() {
        long plano=plano();
        for(int n=1;n<=9;n++) sessao(plano,n,"AGENDADA","COMPARECEU",LocalDate.now().minusDays(12-n));
        long ultima=sessao(plano,10,"AGENDADA","PENDENTE",LocalDate.now().minusDays(1));
        comparecer(ultima);
        assertThat(destinatarios("CONCLUIDO")).containsExactlyInAnyOrder(coordenador,funcionario);
        frequencia.corrigir(ultima,StatusPresenca.FALTA_NAO_JUSTIFICADA,"Conferência da lista",funcionario);
        assertThat(jdbc.queryForObject("select status_plano from plano_tratamento where id=?",String.class,plano)).isEqualTo("ENCERRADO_INCOMPLETO");
        assertThat(destinatarios("CONCLUIDO")).isEmpty();
        assertThat(destinatarios("ENCERRADO_INCOMPLETO")).containsExactlyInAnyOrder(coordenador,funcionario);
    }

    @Autowired private br.edu.upe.sigep.service.impl.ReativacaoPlano reativacao;
    @Autowired private br.edu.upe.sigep.service.impl.PlanoTratamentoService tratamento;

    @Test
    void reativarPreservaNumeroHistoricoERefazSomenteReservasDoCancelamento() {
        long plano=plano();
        long pendente=sessao(plano,1,"AGENDADA","PENDENTE",dataVaga);
        prepararCota();
        comoFuncionario(()->tratamento.cancelarPlano(plano,"Pausa administrativa"));
        var contexto=SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("coordenacao@sigep.example",null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_COORDENADOR")));
        SecurityContextHolder.setContext(contexto);
        try {
            reativacao.reativar(plano,"Retomar os horários reservados");
            assertThat(jdbc.queryForObject("select status from agendamento_sessao where id=?",String.class,pendente)).isEqualTo("AGENDADA");
            assertThat(jdbc.queryForObject("select consumo from cota_mensal",Integer.class)).isOne();
            assertThat(jdbc.queryForObject("select count(*) from agendamento_sessao where plano_id=?",Integer.class,plano)).isOne();
            assertThat(jdbc.queryForObject("select status from data_disponivel_realocacao where agendamento_origem_id=?",String.class,pendente)).isEqualTo("CANCELADA");
        } finally {SecurityContextHolder.clearContext();}
    }

    private void prepararEscala() {
        prepararEscala(false);
    }

    private void prepararEscala(boolean legado) {
        dataVaga = LocalDate.now().plusDays(10);
        especialidade = inserir("""
                insert into especialidade (nome, descricao, ativo)
                values ('Especialidade teste', 'Descrição fictícia', true) returning id
                """);
        profissional = inserir("""
                insert into profissional (nome, conselho, registro_conselho, ativo, especialidade_id, criado_em)
                values ('Profissional teste', 'Conselho', '123', true, ?, now()) returning id
                """, especialidade);
        String colunasTurno = legado ? "" : ", turno, hora_inicio, hora_fim";
        String valoresTurno = legado ? "" : ", 'MANHA', time '08:00', time '12:00'";
        escala = inserir("""
                insert into escala_atendimento (grupo, dia_semana, vigencia_inicio, vigencia_fim,
                    pacientes_por_turno, ativo, profissional_id, especialidade_id%s)
                values ('GRUPO_A', ?, ?, ?, 50, true, ?, ?%s) returning id
                """.formatted(colunasTurno, valoresTurno), DiaSemana.fromLocalDate(dataVaga).ordinal(), dataVaga.minusMonths(1),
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
        return plano(false);
    }

    private long plano(boolean legado) {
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
                    criado_em, paciente_id, especialidade_id, cadastrado_por%s)
                values ('GRUPO_A', ?, 'APROVADA', now(), ?, ?, ?%s) returning id
                """.formatted(legado ? "" : ", encaminhado_em, turno", legado ? "" : ", current_date, 'MANHA'"), dataVaga, paciente, especialidade, funcionario);
        if (!legado) {
            return inserir("""
                    insert into plano_tratamento (status_plano, criado_em, solicitacao_id, aprovado_por,
                        grupo, paciente_id, especialidade_id, limite_complementares)
                    values ('ATIVO', now(), ?, ?, 'GRUPO_A', ?, ?, 2) returning id
                    """, solicitacao, coordenador, paciente, especialidade);
        }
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
        jdbc.update("update agendamento_sessao set data_agendada=current_date-1 where id=?",sessao);
        comoFuncionario(() -> sessoes.registrarPresenca(sessao, StatusPresenca.COMPARECEU));
    }

    private <T> T comoFuncionario(Supplier<T> operacao) {
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "recepcao@sigep.example", null, org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_FUNCIONARIO")));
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
