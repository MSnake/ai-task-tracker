package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.AgentRunStatus;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link AgentRunStatus} в БД строкой.
 */
@WritingConverter
public class AgentRunStatusToStringConverter implements Converter<AgentRunStatus, String> {

    @Override
    public String convert(AgentRunStatus source) {
        return source.name();
    }
}
