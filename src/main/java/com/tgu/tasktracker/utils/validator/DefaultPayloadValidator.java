package com.tgu.tasktracker.utils.validator;

/**
 * Валидатор payload запроса. При ошибке бросает исключение.
 */
public interface DefaultPayloadValidator<T> {

    void validate(T payload);
}
