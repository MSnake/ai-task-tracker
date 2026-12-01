package com.tgu.tasktracker.service;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;

/**
 * Задача, которую диспетчер может запустить, с номером попытки: 1 — обычный запуск, больше 1 — повтор после сбоя.
 */
public record DispatchCandidate(TaskEntity task, int attempt) {
}
