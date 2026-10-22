package com.tgu.tasktracker.config.properties;

import java.util.List;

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

    private Cors cors = new Cors();
    private Icon icon = new Icon();

    @Getter
    @Setter
    public static class Cors {

        /** Разрешённые источники запросов frontend. */
        private List<String> allowedOrigins = List.of("http://localhost:5173");
    }

    @Getter
    @Setter
    public static class Icon {

        /** Максимальный размер загружаемой иконки, байт. */
        private int maxSizeBytes = 1024 * 1024;

        /** Допустимые типы содержимого иконки. */
        private List<String> allowedContentTypes = List.of("image/png", "image/jpeg", "image/webp", "image/svg+xml");

        /** Максимальная длина эмодзи-иконки, символов. */
        private int maxEmojiLength = 16;
    }
}
