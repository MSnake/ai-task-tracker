package com.tgu.tasktracker.mapper.function;

import com.tgu.tasktracker.mapper.entity.AgentRunEntityMapper;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;
import com.tgu.tasktracker.service.AgentRunView;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Маппер составного результата сервиса запусков в {@link AgentRunResponseDto}.
 */
@Component
@RequiredArgsConstructor
public class AgentRunResultMapper {

    private final AgentRunEntityMapper runMapper;

    /**
     * Запуск агента с названием задачи.
     */
    public AgentRunResponseDto viewToResponseDto(AgentRunView view) {
        AgentRunResponseDto dto = runMapper.entityToResponseDto(view.run());
        dto.setTaskTitle(view.taskTitle());
        dto.setTaskKey(view.taskKey());
        dto.setMaxAttempts(view.maxAttempts());
        return dto;
    }
}
