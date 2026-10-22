package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskArtifactType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link TaskArtifactType} из строки БД.
 */
@ReadingConverter
public class StringToTaskArtifactTypeConverter implements Converter<String, TaskArtifactType> {

    @Override
    public TaskArtifactType convert(String source) {
        return TaskArtifactType.valueOf(source);
    }
}
