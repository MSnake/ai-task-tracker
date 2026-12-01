package com.tgu.tasktracker.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Источник текущего времени; инжектируется вместо {@link Clock#systemDefaultZone()} напрямую, чтобы время было
 * подменяемо в тестах.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
