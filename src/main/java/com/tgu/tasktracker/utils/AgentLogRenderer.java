package com.tgu.tasktracker.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбор построчного JSON-потока {@code pi --mode json} в читаемые строки: вызовы инструментов и текст ассистента.
 * Нераспознанные и синтаксически неверные строки (в том числе недописанная последняя строка активного запуска)
 * пропускаются без ошибки.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AgentLogRenderer {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Читаемая строка лога.
     *
     * @param lineIndex номер исходной строки JSON-потока (от 0, считая пустые строки — индексация не меняется при
     *                  дозаписи файла)
     * @param text      читаемый текст без временной метки (её добавляет вызывающий код)
     */
    public record RenderedEntry(int lineIndex, String text) {
    }

    /**
     * Разбирает построчный JSON-поток в список читаемых записей.
     */
    public static List<RenderedEntry> render(String rawJsonLines) {
        List<RenderedEntry> result = new ArrayList<>();
        String[] lines = rawJsonLines.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String text = renderLine(lines[i]);
            if (Objects.nonNull(text)) {
                result.add(new RenderedEntry(i, text));
            }
        }
        return result;
    }

    private static String renderLine(String line) {
        JsonNode node;
        try {
            node = MAPPER.readTree(line);
        } catch (Exception e) {
            return null;
        }
        if (Objects.isNull(node) || !node.isObject()) {
            return null;
        }
        String type = node.path("type").asText("");
        if ("tool_execution_start".equals(type)) {
            return renderToolCall(node);
        }
        if ("message_end".equals(type)) {
            return renderAssistantText(node);
        }
        return null;
    }

    private static String renderToolCall(JsonNode node) {
        String toolName = node.path("toolName").asText("");
        if (toolName.isEmpty()) {
            return null;
        }
        String arg = argFor(toolName, node.path("args"));
        return arg.isEmpty() ? "→ " + toolName : "→ " + toolName + ": " + arg;
    }

    private static String argFor(String toolName, JsonNode args) {
        String field = switch (toolName) {
            case "bash" -> "command";
            case "edit", "write", "read" -> "path";
            default -> null;
        };
        if (Objects.isNull(field)) {
            return "";
        }
        return args.path(field).asText("");
    }

    private static String renderAssistantText(JsonNode node) {
        JsonNode message = node.path("message");
        if (!"assistant".equals(message.path("role").asText(""))) {
            return null;
        }
        JsonNode content = message.path("content");
        if (!content.isArray()) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode item : content) {
            if ("text".equals(item.path("type").asText(""))) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(item.path("text").asText(""));
            }
        }
        return text.length() == 0 ? null : text.toString();
    }
}
