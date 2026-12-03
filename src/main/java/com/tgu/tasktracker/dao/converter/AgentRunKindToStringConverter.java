package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.AgentRunKind;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link AgentRunKind} в БД строкой.
 */
@WritingConverter
public class AgentRunKindToStringConverter implements Converter<AgentRunKind, String> {

    @Override
    public String convert(AgentRunKind source) {
        return source.name();
    }
}
