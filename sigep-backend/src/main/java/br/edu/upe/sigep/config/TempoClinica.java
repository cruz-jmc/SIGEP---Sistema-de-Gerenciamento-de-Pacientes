package br.edu.upe.sigep.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class TempoClinica {
    @Bean
    Clock relogioClinica() { return Clock.system(ZoneId.of("America/Recife")); }
}
