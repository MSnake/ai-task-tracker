package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.AgentRunKind;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link AgentRunKind} из строки БД.
 */
@ReadingConverter
public class StringToAgentRunKindConverter implements Converter<String, AgentRunKind> {

    @Override
    public AgentRunKind convert(String source) {
        return AgentRunKind.valueOf(source);
    }
}
