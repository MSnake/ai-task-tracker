package com.example.calculator.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Свойства приложения (префикс {@code app}).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private History history = new History();
    private Calculator calculator = new Calculator();

    @Getter
    @Setter
    public static class History {

        /** Максимум записей истории на сессию. */
        private int maxPerSession = 50;
    }

    @Getter
    @Setter
    public static class Calculator {

        /** Максимальная длина выражения. */
        private int maxExpressionLength = 500;

        /** Максимальная глубина вложенности скобок. */
        private int maxDepth = 100;
    }
}
