package com.tgu.tasktracker.config.properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс AppProperties")
class AppPropertiesTest {

    @Nested
    @DisplayName("Профиль агента")
    class ProfileTest {

        @Test
        @DisplayName("Формат лога по умолчанию — TEXT")
        void testDefaultLogFormatIsText() {
            AppProperties.Profile profile = new AppProperties.Profile();

            assertEquals(AppProperties.LogFormat.TEXT, profile.getLogFormat());
        }
    }
}
