package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskStatus;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link TaskStatus} в БД строкой.
 */
@WritingConverter
public class TaskStatusToStringConverter implements Converter<TaskStatus, String> {

    @Override
    public String convert(TaskStatus source) {
        return source.name();
    }
}
