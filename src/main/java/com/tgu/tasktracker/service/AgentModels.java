package com.tgu.tasktracker.service;

import java.util.List;

/**
 * Модели LLM агента.
 *
 * @param models       доступные модели (провайдер/модель)
 * @param defaultModel модель агента по умолчанию; {@code null}, если определить её не удалось
 */
public record AgentModels(List<String> models, String defaultModel) {
}
