package br.edu.upe.sigep.integration;

import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@Import(PostgresIntegracao.class)
class FluxoClinicoHttpIT {
    @LocalServerPort int porta;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder senhas;
    @Autowired JsonMapper json;
    HttpClient http;
    final LocalDate inicio=LocalDate.now(ZoneId.of("America/Recife")).plusDays(2);

    @BeforeEach void preparar(){
        limpar();
        http=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        for(String perfil:new String[]{"COORDENADOR","FUNCIONARIO"})
            jdbc.update("insert into usuario(nome,email,senha_hash,perfil,ativo,criado_em) values(?,?,?,?,true,now())",
                    perfil,perfil.toLowerCase()+"@sigep.example",senhas.encode("senha-interna-de-teste"),perfil);
    }
    @AfterEach void limpar(){
        jdbc.execute("""
            truncate table ocorrencia_notificacao,notificacao_usuario,data_disponivel_realocacao,agendamento_sessao,
            plano_tratamento,solicitacao_agendamento,escala_atendimento,cota_mensal,paciente,profissional,especialidade,
            auditoria,usuario,atestado,pendencia_tratamento,decisao_solicitacao
            """);
    }
    JsonNode chamar(String metodo,String path,Object body,int esperado) throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+porta+"/api/"+path));
        if(!metodo.equals("GET")){
            var csrf=chamar("GET","auth/csrf",null,200);
            req.header(csrf.get("headerName").asString(),csrf.get("token").asString());
        }
        boolean login=path.equals("auth/login");
        String payload=body==null?"":body instanceof String txt?txt:json.writeValueAsString(body);
        req.header("Content-Type",login?"application/x-www-form-urlencoded":body instanceof String?"text/plain":"application/json");
        var resposta=http.send(req.method(metodo,HttpRequest.BodyPublishers.ofString(payload)).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(resposta.statusCode()).as("%s %s: %s",metodo,path,resposta.body()).isEqualTo(esperado);
        return resposta.body().isBlank()?json.nullNode():json.readTree(resposta.body());
    }
    void login(String perfil) throws Exception {
        chamar("POST","auth/login","email="+perfil+"%40sigep.example&password=senha-interna-de-teste",200);
    }
    long cadastrar(String path,Map<String,?> corpo)throws Exception{return chamar("POST",path,corpo,201).get("id").asLong();}

    @Test void cadastroConservaVinculosEValidacaoDeEscala() throws Exception {
        login("coordenador");
        var dados=Map.of("nome","Terapia","descricao","Tratamento");
        long esp=cadastrar("especialidades",dados);
        chamar("POST","especialidades",dados,400);
        chamar("PUT","especialidades/"+esp,Map.of("nome","Terapia motora","descricao","Sessões"),200);
        chamar("GET","especialidades/ativas",null,200);
        chamar("PATCH","especialidades/"+esp+"/ativo?ativo=false",null,200);
        chamar("PATCH","especialidades/"+esp+"/ativo?ativo=true",null,200);
        var prof=Map.of("nome","Profissional","conselho","CREFITO","registroConselho","001","especialidadeId",esp);
        long pro=cadastrar("profissionais",prof);
        chamar("POST","profissionais",prof,400);
        chamar("PUT","profissionais/"+pro,prof,200);
        chamar("GET","profissionais/ativos",null,200);
        chamar("PATCH","profissionais/"+pro+"/ativo?ativo=false",null,200);
        chamar("PATCH","profissionais/"+pro+"/ativo?ativo=true",null,200);
        var esc=escala(esp,pro,"SEGUNDA");
        long id=cadastrar("escalas",esc);
        chamar("POST","escalas",esc,409);
        chamar("GET","escalas/"+id,null,200);
        chamar("GET","escalas/profissional/"+pro+"/ativas",null,200);
        chamar("PUT","escalas/"+id,esc,200);
        chamar("DELETE","escalas/"+id,null,204);
        var cota=Map.of("especialidadeId",esp,"mesReferencia",inicio.getMonthValue(),"anoReferencia",inicio.getYear(),"qtdCotaLimite",12);
        long c=cadastrar("cotas",cota);
        chamar("GET","cotas/"+c,null,200);
        chamar("PUT","cotas/"+c,cota,200);
        assertThat(chamar("GET","cotas/disponibilidade?especialidadeId="+esp+"&data="+inicio,null,200).asBoolean()).isTrue();
        assertThat(chamar("GET","auditorias/tabela/escala_atendimento",null,200).size()).isGreaterThanOrEqualTo(2);
    }
    Map<String,Object> escala(long esp,long pro,String dia) {
        return Map.of("especialidadeId",esp,"profissionalId",pro,"diaSemana",dia,"grupo","GRUPO_A","turno","MANHA",
                "horaInicio","08:00","horaFim","12:00","vigenciaInicio",inicio.toString(),"vigenciaFim",inicio.plusYears(1).toString(),"pacientesPorTurno",4);
    }

    @Test void decisaoReenvioAprovacaoECancelamentoMantemHistorico() throws Exception {
        login("coordenador");
        long esp=cadastrar("especialidades",Map.of("nome","Terapia clínica","descricao","Operacional"));
        chamar("PUT","especialidades/"+esp+"/limite-complementares?limite=2",null,204);
        long pro=cadastrar("profissionais",Map.of("nome","Profissional","conselho","CREFITO","registroConselho","01","especialidadeId",esp));
        long pac=cadastrar("pacientes",Map.of("nomeCompleto","Paciente fictício","cpf","52998224725","cartaoSus","700000000000005",
                "telefone","81900000000","endereco","Endereço de teste","ubsOrigem","UBS teste","dataNascimento","2000-01-01"));
        for(var dia:br.edu.upe.sigep.enums.DiaSemana.values()) cadastrar("escalas",escala(esp,pro,dia.name()));
        for(int i=0;i<6;i++){
            var mes=YearMonth.from(inicio).plusMonths(i);
            cadastrar("cotas",Map.of("especialidadeId",esp,"mesReferencia",mes.getMonthValue(),"anoReferencia",mes.getYear(),"qtdCotaLimite",5));
        }
        var pedido=Map.of("especialidadeId",esp,"profissionalId",pro,"pacienteId",pac,"encaminhadoEm",inicio.minusDays(2).toString(),"turno","MANHA","dataAtendimentoInicial",inicio.toString());
        chamar("POST","auth/logout",null,200);login("funcionario");
        long sol=cadastrar("solicitacoes",pedido);
        chamar("GET","solicitacoes/"+sol,null,200);
        chamar("GET","solicitacoes/paciente/"+pac,null,200);
        chamar("GET","solicitacoes/status/PENDENTE",null,200);
        chamar("POST","solicitacoes",pedido,409);
        chamar("POST","auth/logout",null,200);login("coordenador");
        chamar("GET","solicitacoes/pendentes",null,200);
        chamar("PATCH","solicitacoes/"+sol+"/rejeitar","Conferir encaminhamento",200);
        chamar("POST","auth/logout",null,200);login("funcionario");
        chamar("PUT","solicitacoes/"+sol+"/reenviar",pedido,200);
        chamar("POST","auth/logout",null,200);login("coordenador");
        var previa=chamar("POST","solicitacoes/"+sol+"/previa",Map.of(),200);
        assertThat(previa.get("datas").size()).isEqualTo(10);
        chamar("PATCH","solicitacoes/"+sol+"/aprovar",Map.of(),200);
        assertThat(chamar("GET","solicitacoes/"+sol+"/decisoes",null,200).size()).isEqualTo(2);
        var plano=chamar("GET","planos-tratamento/solicitacao/"+sol,null,200).get("id").asLong();
        chamar("GET","planos-tratamento/paciente/"+pac+"/status/ATIVO",null,200);
        var sessoes=chamar("GET","agendamentos-sessoes/plano/"+plano,null,200);
        assertThat(sessoes.size()).isEqualTo(10);
        long sessao=sessoes.get(0).get("id").asLong();
        chamar("PATCH","agendamentos-sessoes/"+sessao+"/presenca",Map.of("status","COMPARECEU"),409);
        chamar("PATCH","agendamentos-sessoes/"+sessao+"/cancelar",Map.of("motivo","Impedimento administrativo"),200);
        var reserva=chamar("GET","realocacoes/sugerir?criterio=ORDEM_DISPONIBILIZACAO",null,200);
        assertThat(chamar("GET","realocacoes/"+reserva.get("id").asLong()+"/elegiveis",null,200).size()).isGreaterThan(0);
        assertThat(reserva.get("agendamentoOrigemId").asLong()).isEqualTo(sessao);
        assertThat(jdbc.queryForObject("select count(*) from decisao_solicitacao where solicitacao_id=?",Integer.class,sol)).isEqualTo(2);
        assertThat(chamar("GET","auditorias/tabela/agendamento_sessao",null,200).size()).isGreaterThanOrEqualTo(10);
    }
}
