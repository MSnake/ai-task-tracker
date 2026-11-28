package com.tgu.tasktracker.config;

import javax.sql.DataSource;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;

import org.springframework.boot.autoconfigure.liquibase.LiquibaseProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Включает {@code @Scheduled} и блокировки плановых задач между экземплярами backend (ShedLock). Приложение работает на
 * R2DBC, поэтому общего {@link DataSource} нет: блокировки используют отдельное JDBC-подключение с теми же параметрами,
 * что и Liquibase. Блокировка берётся раз в интервал планового запуска, поэтому пул подключений не нужен.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")
@EnableConfigurationProperties(LiquibaseProperties.class)
public class SchedulingConfig {

    @Bean
    public LockProvider lockProvider(LiquibaseProperties liquibase) {
        DataSource dataSource = new DriverManagerDataSource(liquibase.getUrl(), liquibase.getUser(),
                liquibase.getPassword());
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
