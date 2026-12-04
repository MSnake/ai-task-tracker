package com.tgu.tasktracker.config.properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс AppProperties")
class AppPropertiesTest {

    @Nested
    @DisplayName("Задания агентам")
    class PromptsTest {

        @Test
        @DisplayName("Задания исполнителя и AI-Reviewer отсылают к каталогу навыков")
        void testPromptsMentionSkillsIndex() {
            AppProperties.Agent agent = new AppProperties().getAgent();

            assertTrue(agent.getTaskPrompt().contains("skills/INDEX.md"));
            assertTrue(agent.getReviewPrompt().contains("skills/INDEX.md"));
            assertTrue(agent.getReviewPrompt().contains("submit_review"));
        }
    }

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
