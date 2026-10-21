package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskIconType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link TaskIconType} из строки БД.
 */
@ReadingConverter
public class StringToTaskIconTypeConverter implements Converter<String, TaskIconType> {

    @Override
    public TaskIconType convert(String source) {
        return TaskIconType.valueOf(source);
    }
}
