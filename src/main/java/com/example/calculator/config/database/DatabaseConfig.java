package com.example.calculator.config.database;

import java.util.List;

import com.example.calculator.dao.converter.AngleUnitToStringConverter;
import com.example.calculator.dao.converter.InstantToLongConverter;
import com.example.calculator.dao.converter.LongToInstantConverter;
import com.example.calculator.dao.converter.StringToAngleUnitConverter;

import io.r2dbc.spi.ConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.r2dbc.convert.R2dbcCustomConversions;
import org.springframework.data.r2dbc.dialect.DialectResolver;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;

/**
 * Конфигурация R2DBC: пользовательские конвертеры и транзакции.
 */
@Configuration
public class DatabaseConfig {

    @Bean
    public R2dbcCustomConversions r2dbcCustomConversions(ConnectionFactory connectionFactory) {
        return R2dbcCustomConversions.of(DialectResolver.getDialect(connectionFactory), List.of(
                new AngleUnitToStringConverter(),
                new StringToAngleUnitConverter(),
                new InstantToLongConverter(),
                new LongToInstantConverter()));
    }

    @Bean
    public TransactionalOperator transactionalOperator(ReactiveTransactionManager transactionManager) {
        return TransactionalOperator.create(transactionManager);
    }
}
