package com.tgu.tasktracker.dao.converter;

import com.tgu.tasktracker.dao.model.type.TaskCommentKind;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link TaskCommentKind} из строки БД.
 */
@ReadingConverter
public class StringToTaskCommentKindConverter implements Converter<String, TaskCommentKind> {

    @Override
    public TaskCommentKind convert(String source) {
        return TaskCommentKind.valueOf(source);
    }
}
