package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskStatus;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link TaskStatus} из строки БД.
 */
@ReadingConverter
public class StringToTaskStatusConverter implements Converter<String, TaskStatus> {

    @Override
    public TaskStatus convert(String source) {
        return TaskStatus.valueOf(source);
    }
}
