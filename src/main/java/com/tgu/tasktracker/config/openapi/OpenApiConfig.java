package com.tgu.tasktracker.config.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Описание OpenAPI.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("Трекер задач для ИИ-агентов")
                .description("API канбан-доски: задачи, статусы, иконки и журнал вопросов-ответов")
                .version("1.0"));
    }
}
