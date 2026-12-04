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

    @Test
    @DisplayName("Пустая и корректная модель допустимы")
    void testModelOk() {
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача").agentModel(null).build()));
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача").agentModel("opencode/flint-40b-free").build()));
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача")
                .agentModel("openrouter/~anthropic/claude-sonnet-latest").build()));
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача").agentModel("opencode/model#high").build()));
    }

    @Test
    @DisplayName("Модель с флагом, пробелами или слишком длинная -> ошибка")
    void testModelInvalid() {
        assertThrows(ValidationException.class, () -> validator.validate(TaskEntity.builder().title("Задача").agentModel("--yolo").build()));
        assertThrows(ValidationException.class, () -> validator.validate(TaskEntity.builder().title("Задача").agentModel("a b").build()));
        assertThrows(ValidationException.class, () -> validator.validate(TaskEntity.builder().title("Задача").agentModel("a;rm").build()));
        assertThrows(ValidationException.class, () -> validator.validate(TaskEntity.builder().title("Задача").agentModel("a".repeat(129)).build()));
    }

    @Test
    @DisplayName("Пустое и корректное решение допустимы, с U+FFFD -> ошибка")
    void testSolutionReplacementChar() {
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача").solution(null).build()));
        assertDoesNotThrow(() -> validator.validate(TaskEntity.builder().title("Задача").solution("Готово").build()));
        assertThrows(ValidationException.class,
                () -> validator.validate(TaskEntity.builder().title("Задача").solution("Готов\uFFFDо").build()));
    }
}
