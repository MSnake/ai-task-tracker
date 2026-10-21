package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskIconType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link TaskIconType} в БД строкой.
 */
@WritingConverter
public class TaskIconTypeToStringConverter implements Converter<TaskIconType, String> {

    @Override
    public String convert(TaskIconType source) {
        return source.name();
    }
}
