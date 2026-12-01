package com.tgu.tasktracker.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс AgentLogRenderer")
class AgentLogRendererTest {

    @Test
    @DisplayName("tool_execution_start: bash показывает команду")
    void testBashToolCall() {
        String raw = "{\"type\":\"tool_execution_start\",\"toolCallId\":\"t1\",\"toolName\":\"bash\","
                + "\"args\":{\"command\":\"ls -la\"}}";

        assertEquals(List.of(new AgentLogRenderer.RenderedEntry(0, "→ bash: ls -la")), AgentLogRenderer.render(raw));
    }

    @Test
    @DisplayName("tool_execution_start: edit и write показывают путь, read — путь, неизвестный тул — только имя")
    void testOtherToolCalls() {
        String raw = String.join("\n",
                "{\"type\":\"tool_execution_start\",\"toolName\":\"edit\",\"args\":{\"path\":\"src/Foo.java\"}}",
                "{\"type\":\"tool_execution_start\",\"toolName\":\"write\",\"args\":{\"path\":\"README.md\"}}",
                "{\"type\":\"tool_execution_start\",\"toolName\":\"read\",\"args\":{\"path\":\"pom.xml\"}}",
                "{\"type\":\"tool_execution_start\",\"toolName\":\"mcp__tracker__get_task\",\"args\":{\"taskId\":\"1\"}}");

        assertEquals(List.of(
                new AgentLogRenderer.RenderedEntry(0, "→ edit: src/Foo.java"),
                new AgentLogRenderer.RenderedEntry(1, "→ write: README.md"),
                new AgentLogRenderer.RenderedEntry(2, "→ read: pom.xml"),
                new AgentLogRenderer.RenderedEntry(3, "→ mcp__tracker__get_task")), AgentLogRenderer.render(raw));
    }

    @Test
    @DisplayName("message_end ассистента с текстом показывается; toolCall в том же событии не дублируется")
    void testAssistantTextMessage() {
        String raw = "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
                + "[{\"type\":\"toolCall\",\"name\":\"bash\",\"arguments\":{\"command\":\"ls\"}}]}}\n"
                + "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
                + "[{\"type\":\"text\",\"text\":\"Готово.\"}]}}";

        assertEquals(List.of(new AgentLogRenderer.RenderedEntry(1, "Готово.")), AgentLogRenderer.render(raw));
    }

    @Test
    @DisplayName("message_end не-ассистента (user/system/toolResult) пропускается")
    void testNonAssistantMessagesSkipped() {
        String raw = String.join("\n",
                "{\"type\":\"message_end\",\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"привет\"}]}}",
                "{\"type\":\"message_end\",\"message\":{\"role\":\"system\",\"content\":\"\"}}",
                "{\"type\":\"message_end\",\"message\":{\"role\":\"toolResult\",\"content\":[{\"type\":\"text\",\"text\":\"ok\"}]}}");

        assertTrue(AgentLogRenderer.render(raw).isEmpty());
    }

    @Test
    @DisplayName("tool_execution_update/_end, неизвестный type, битая и пустая строка пропускаются без ошибки")
    void testSkipsNoiseAndInvalidLines() {
        String raw = String.join("\n",
                "{\"type\":\"session\",\"version\":3}",
                "{\"type\":\"tool_execution_update\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
                "{\"type\":\"tool_execution_end\",\"toolName\":\"bash\",\"result\":{}}",
                "не json вообще",
                "",
                "{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"pwd\"",
                "{\"type\":\"turn_end\"}");

        assertTrue(AgentLogRenderer.render(raw).isEmpty());
    }

    @Test
    @DisplayName("Многострочный текст ассистента остаётся одной записью с переносами строк внутри")
    void testMultilineAssistantText() {
        String raw = "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
                + "[{\"type\":\"text\",\"text\":\"Строка 1\\nСтрока 2\"}]}}";

        assertEquals(List.of(new AgentLogRenderer.RenderedEntry(0, "Строка 1\nСтрока 2")), AgentLogRenderer.render(raw));
    }
}
