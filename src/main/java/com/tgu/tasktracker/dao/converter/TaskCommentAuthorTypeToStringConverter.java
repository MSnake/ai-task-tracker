package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link TaskCommentAuthorType} в БД строкой.
 */
@WritingConverter
public class TaskCommentAuthorTypeToStringConverter implements Converter<TaskCommentAuthorType, String> {

    @Override
    public String convert(TaskCommentAuthorType source) {
        return source.name();
    }
}
