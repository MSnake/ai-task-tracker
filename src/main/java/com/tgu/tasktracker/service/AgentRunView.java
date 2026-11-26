package com.tgu.tasktracker.service;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;

/**
 * Запуск агента вместе с названием задачи (пусто для запуска по всем задачам).
 */
public record AgentRunView(AgentRunEntity run, String taskTitle) {
}
