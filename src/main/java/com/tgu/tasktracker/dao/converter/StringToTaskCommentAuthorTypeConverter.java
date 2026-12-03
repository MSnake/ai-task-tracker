package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link TaskCommentAuthorType} из строки БД.
 */
@ReadingConverter
public class StringToTaskCommentAuthorTypeConverter implements Converter<String, TaskCommentAuthorType> {

    @Override
    public TaskCommentAuthorType convert(String source) {
        return TaskCommentAuthorType.valueOf(source);
    }
}
