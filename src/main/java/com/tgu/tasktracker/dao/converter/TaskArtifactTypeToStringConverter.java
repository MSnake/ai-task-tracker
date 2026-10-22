package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskArtifactType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link TaskArtifactType} в БД строкой.
 */
@WritingConverter
public class TaskArtifactTypeToStringConverter implements Converter<TaskArtifactType, String> {

    @Override
    public String convert(TaskArtifactType source) {
        return source.name();
    }
}
