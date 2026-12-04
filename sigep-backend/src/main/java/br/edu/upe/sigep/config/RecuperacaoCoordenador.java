package br.edu.upe.sigep.config;

import br.edu.upe.sigep.validation.PoliticaSenha;
import java.io.Console;
import java.util.Arrays;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("dev")
@ConditionalOnProperty(name = "sigep.recuperar-coordenador", havingValue = "true")
public class RecuperacaoCoordenador implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transacoes;

    public RecuperacaoCoordenador(JdbcTemplate jdbc, PasswordEncoder encoder, TransactionTemplate transacoes) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.transacoes = transacoes;
    }

    @Override
    public void run(ApplicationArguments args) {
        Console console = System.console();
        if (console == null) throw new IllegalStateException("A recuperação exige um terminal local.");
        char[] entrada = console.readPassword("Nova senha do coordenador: ");
        if (entrada == null) throw new IllegalStateException("Operação interrompida.");
        try {
            String senha = new String(entrada);
            if (!PoliticaSenha.valida(senha)) throw new IllegalArgumentException("Senha fora da política.");
            String hash = encoder.encode(senha);
            transacoes.executeWithoutResult(tx -> {
                Long id = jdbc.queryForObject("""
                        update usuario set senha_hash=?, revisao_credenciais=revisao_credenciais+1
                        where perfil='COORDENADOR' and ativo returning id
                        """, Long.class, hash);
                jdbc.update("""
                        insert into auditoria(ator, tabela_nome, registro_id, acao, criado_em, justificativa)
                        values ('SISTEMA','usuario',?,'ALTERACAO_CREDENCIAIS',localtimestamp,'Recuperação administrativa no servidor')
                        """, id);
            });
        } finally {
            Arrays.fill(entrada, '\0');
        }
    }
}
