package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.AgentRunStatus;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link AgentRunStatus} из строки БД.
 */
@ReadingConverter
public class StringToAgentRunStatusConverter implements Converter<String, AgentRunStatus> {

    @Override
    public AgentRunStatus convert(String source) {
        return AgentRunStatus.valueOf(source);
    }
}
