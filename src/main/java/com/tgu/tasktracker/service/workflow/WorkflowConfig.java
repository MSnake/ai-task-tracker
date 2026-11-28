package com.tgu.tasktracker.service.workflow;

import java.time.Duration;

import com.tgu.tasktracker.config.properties.AppProperties;

/**
 * Политика работы агентов из {@code WORKFLOW.md} (с подстановкой значений по умолчанию из {@code application.yml}).
 *
 * @param defaultAgent   идентификатор агента по умолчанию
 * @param maxConcurrent  максимум одновременно активных запусков
 * @param idleTimeout    время без активности лога до остановки запуска
 * @param hookTimeout    максимальное время выполнения одного хука
 * @param hooks          хуки жизненного цикла каталога задачи
 * @param promptTemplate Mustache-шаблон задания агенту
 */
public record WorkflowConfig(String defaultAgent, int maxConcurrent, Duration idleTimeout, Duration hookTimeout,
                             AppProperties.Hooks hooks, String promptTemplate) {
}
