package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskCommentKind;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link TaskCommentKind} в БД строкой.
 */
@WritingConverter
public class TaskCommentKindToStringConverter implements Converter<TaskCommentKind, String> {

    @Override
    public String convert(TaskCommentKind source) {
        return source.name();
    }
}
