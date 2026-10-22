package com.tgu.tasktracker.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс TaskValidator")
class TaskValidatorTest {

    private final TaskValidator validator = new TaskValidator();

    private TaskEntity task(String agent) {
        return TaskEntity.builder().title("Задача").agent(agent).build();
    }

    @Test
    @DisplayName("Пустой агент и корректный идентификатор допустимы")
    void testAgentOk() {
        assertDoesNotThrow(() -> validator.validate(task(null)));
        assertDoesNotThrow(() -> validator.validate(task("claude")));
        assertDoesNotThrow(() -> validator.validate(task("open-code_1.2")));
    }

    @Test
    @DisplayName("Недопустимые символы или слишком длинный идентификатор агента -> ошибка")
    void testAgentInvalid() {
        assertThrows(ValidationException.class, () -> validator.validate(task("pi; rm -rf")));
        assertThrows(ValidationException.class, () -> validator.validate(task("a".repeat(33))));
    }
}
