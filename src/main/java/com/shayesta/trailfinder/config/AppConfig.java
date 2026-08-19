package com.shayesta.trailfinder.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AppConfig {

    /**
     * Injected rather than called statically so tests and eval runs can pin "today" -- results here
     * depend heavily on the date, and a suite that passes in August and fails in March is not a suite.
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
