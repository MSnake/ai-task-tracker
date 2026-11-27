package com.tgu.tasktracker.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Класс WorkspaceValidator")
class WorkspaceValidatorTest {

    private final WorkspaceValidator validator = new WorkspaceValidator();

    private WorkspaceEntity workspace(String code, String name) {
        return WorkspaceEntity.builder().code(code).name(name).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"T", "TEAM", "TEAMCVSI", "A1B2C3D4E5"})
    @DisplayName("Допустимые коды проходят проверку")
    void testValidCode(String code) {
        assertDoesNotThrow(() -> validator.validate(workspace(code, "Команда")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"1ABC", "TOOLONGCODE1", "TE AM", "КОМАНДА", "TEAM-1", "team", " TEAM"})
    @DisplayName("Недопустимые коды отклоняются")
    void testInvalidCode(String code) {
        assertThrows(ValidationException.class, () -> validator.validate(workspace(code, "Команда")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("Пустое название отклоняется")
    void testBlankName(String name) {
        assertThrows(ValidationException.class, () -> validator.validate(workspace("TEAM", name)));
    }

    @Test
    @DisplayName("Слишком длинные название и описание отклоняются")
    void testTooLong() {
        assertThrows(ValidationException.class, () -> validator.validate(workspace("TEAM", "н".repeat(129))));
        WorkspaceEntity longDescription = workspace("TEAM", "Команда");
        longDescription.setDescription("о".repeat(4001));
        assertThrows(ValidationException.class, () -> validator.validate(longDescription));
    }
}
