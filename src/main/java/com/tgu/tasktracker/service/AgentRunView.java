package com.tgu.tasktracker.service;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;

/**
 * Запуск агента вместе с названием и ключом задачи (пусто для старых запусков по всем задачам).
 */
public record AgentRunView(AgentRunEntity run, String taskTitle, String taskKey) {
}
