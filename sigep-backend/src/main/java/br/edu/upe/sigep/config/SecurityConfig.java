package br.edu.upe.sigep.config;

import br.edu.upe.sigep.service.UsuarioDetailsService;
import br.edu.upe.sigep.repository.UsuarioRepository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;

@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
public class SecurityConfig {

    private static void responder(jakarta.servlet.http.HttpServletResponse resposta,
                                  int status, String corpo) throws java.io.IOException {
        resposta.setStatus(status);
        resposta.setContentType("application/json;charset=UTF-8");
        resposta.getWriter().write(corpo);
    }

    @Bean
    public AuthenticationProvider authenticationProvider(
            UsuarioDetailsService usuarioDetailsService,
            PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider provider =
                new DaoAuthenticationProvider(usuarioDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return provider;
    }

    @Bean
    public CookieCsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, UsuarioRepository usuarios,
            CookieCsrfTokenRepository csrfTokenRepository) throws Exception {

        return http
                .requestCache(cache -> cache.disable())
                .exceptionHandling(erros -> erros
                        .authenticationEntryPoint((req, res, ex) -> responder(res, 401, "{\"erro\":\"Sessão necessária.\"}"))
                        .accessDeniedHandler((req, res, ex) -> responder(res, 403, "{\"erro\":\"Acesso negado.\"}")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST,"/api/solicitacoes/{id}/previa").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.PUT,"/api/solicitacoes/{id}/reenviar").hasRole("FUNCIONARIO")
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/especialidades/{id}/limite-complementares").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/usuarios/me/credenciais").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/usuarios/{id}/senha").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.PATCH, "/api/usuarios/{id}/reativar","/api/planos-tratamento/{id}/reativar").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.GET,
                                "/api/usuarios",
                                "/api/usuarios/{id:[+-]?[0-9]+}"
                        ).hasRole("COORDENADOR")

                        .requestMatchers(HttpMethod.POST,
                                "/api/usuarios"
                        ).hasRole("COORDENADOR")

                        .requestMatchers(HttpMethod.PUT,
                                "/api/usuarios/{id:[+-]?[0-9]+}",
                                "/api/usuarios/coordenador/credenciais"
                        ).hasRole("COORDENADOR")

                        .requestMatchers(HttpMethod.DELETE,
                                "/api/usuarios/{id:[+-]?[0-9]+}"
                        ).hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.GET,
                                "/api/auditorias/usuario/{usuarioId:[+-]?[0-9]+}",
                                "/api/auditorias/tabela/{tabelaNome}",
                                "/api/auditorias/registro/{registroId:[+-]?[0-9]+}",
                                "/api/auditorias/cronologica").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.POST,
                                "/api/auditorias").denyAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/notificacoes",
                                "/api/relatorios/agenda", "/api/relatorios/frequencia", "/api/relatorios/cotas", "/api/relatorios/solicitacoes",
                                "/api/pacientes",
                                "/api/pacientes/{id:[+-]?[0-9]+}",
                                "/api/pacientes/ativos",
                                "/api/profissionais",
                                "/api/profissionais/{id:[+-]?[0-9]+}",
                                "/api/profissionais/ativos",
                                "/api/especialidades",
                                "/api/especialidades/{id:[+-]?[0-9]+}",
                                "/api/especialidades/ativas",
                                "/api/solicitacoes/{id}/decisoes",
                                "/api/solicitacoes",
                                "/api/solicitacoes/{id:[+-]?[0-9]+}",
                                "/api/solicitacoes/paciente/{pacienteId:[+-]?[0-9]+}",
                                "/api/solicitacoes/status/{status}",
                                "/api/planos-tratamento",
                                "/api/planos-tratamento/{id:[+-]?[0-9]+}",
                                "/api/planos-tratamento/solicitacao/{solicitacaoId:[+-]?[0-9]+}",
                                "/api/planos-tratamento/paciente/{pacienteId:[+-]?[0-9]+}/status/{status}",
                                "/api/agendamentos-sessoes",
                                "/api/agendamentos-sessoes/{id:[+-]?[0-9]+}",
                                "/api/agendamentos-sessoes/plano/{planoId:[+-]?[0-9]+}",
                                "/api/agendamentos-sessoes/plano/{planoId:[+-]?[0-9]+}/presencas/{status}",
                                "/api/escalas",
                                "/api/escalas/profissional/{profissionalId:[+-]?[0-9]+}/ativas",
                                "/api/escalas/{escalaId:[+-]?[0-9]+}",
                                "/api/cotas-mensais",
                                "/api/cotas-mensais/{id:[+-]?[0-9]+}",
                                "/api/cotas-mensais/disponibilidade",
                                "/api/cotas",
                                "/api/cotas/{id:[+-]?[0-9]+}",
                                "/api/cotas/disponibilidade",
                                "/api/realocacoes/{id}/elegiveis",
                                "/api/realocacoes/disponiveis",
                                "/api/realocacoes/sugerir").hasAnyRole("COORDENADOR", "FUNCIONARIO")
                        .requestMatchers(HttpMethod.POST,"/api/pendencias/{id}/resolver").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.GET, "/api/pendencias", "/api/solicitacoes/pendentes").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.PATCH, "/api/solicitacoes/{id}/aprovar",
                                "/api/solicitacoes/{id}/rejeitar").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.POST, "/api/solicitacoes").hasRole("FUNCIONARIO")
                        .requestMatchers(HttpMethod.POST, "/api/cotas", "/api/cotas-mensais").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/cotas/{id}", "/api/cotas-mensais/{id}").hasRole("COORDENADOR")
                        .requestMatchers(HttpMethod.POST,
                                "/api/pacientes",
                                "/api/agendamentos-sessoes/{id}/atestado",
                                "/api/profissionais",
                                "/api/especialidades",
                                "/api/escalas").hasAnyRole("COORDENADOR", "FUNCIONARIO")
                        .requestMatchers(HttpMethod.PUT,
                                "/api/pacientes/{id:[+-]?[0-9]+}",
                                "/api/profissionais/{id:[+-]?[0-9]+}",
                                "/api/especialidades/{id:[+-]?[0-9]+}",
                                "/api/escalas/{escalaId:[+-]?[0-9]+}").hasAnyRole("COORDENADOR", "FUNCIONARIO")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/notificacoes/{id:[+-]?[0-9]+}/lida",
                                "/api/pacientes/{id:[+-]?[0-9]+}/reativar",
                                "/api/profissionais/{id:[+-]?[0-9]+}/ativo",
                                "/api/especialidades/{id:[+-]?[0-9]+}/ativo",
                                "/api/planos-tratamento/{id:[+-]?[0-9]+}/cancelar",
                                "/api/agendamentos-sessoes/{id:[+-]?[0-9]+}/correcao",
                                "/api/agendamentos-sessoes/{id:[+-]?[0-9]+}/presenca",
                                "/api/agendamentos-sessoes/{id:[+-]?[0-9]+}/cancelar",
                                "/api/realocacoes/{id:[+-]?[0-9]+}/realocar").hasAnyRole("COORDENADOR", "FUNCIONARIO")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/pacientes/{id:[+-]?[0-9]+}",
                                "/api/notificacoes/{id:[+-]?[0-9]+}",
                                "/api/escalas/{escalaId:[+-]?[0-9]+}").hasAnyRole("COORDENADOR", "FUNCIONARIO")
                        .anyRequest().denyAll()
                )
                .formLogin(form -> form
                        .loginProcessingUrl("/api/auth/login")
                        .usernameParameter("email")
                        .successHandler((req, res, auth) -> responder(res, 200, "{\"autenticado\":true}"))
                        .failureHandler((req, res, ex) -> responder(res, 401, "{\"erro\":\"Credenciais inválidas.\"}"))
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((req, res, auth) -> responder(res, 200, "{\"autenticado\":false}"))
                )
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
                .addFilterBefore(new ValidadeSessaoFilter(usuarios), CsrfFilter.class)
                .build();
    }
}