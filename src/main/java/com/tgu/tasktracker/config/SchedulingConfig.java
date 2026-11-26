package com.tgu.tasktracker.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Включает {@code @Scheduled}: на нём работает наблюдатель за запусками агентов.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
