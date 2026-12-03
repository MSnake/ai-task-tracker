package com.tgu.tasktracker.service.workflow;

import java.time.Duration;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;
import com.samskivert.mustache.Template;
import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.type.TaskStatus;

import org.springframework.boot.convert.DurationStyle;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбор {@code WORKFLOW.md}: YAML front matter между строками {@code ---} и Mustache-шаблон в теле.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkflowParser {

    private static final String DELIMITER = "---";
    private static final Set<String> ROOT_KEYS = Set.of("default-agent", "max-concurrent", "idle-timeout",
            "hook-timeout", "hooks", "active-statuses", "retry", "review-prompt", "review-agent", "review-model", "review");
    private static final Set<String> REVIEW_KEYS = Set.of("max-rounds");
    private static final Set<String> RETRY_KEYS = Set.of("max-attempts", "backoff", "max-backoff");
    private static final Set<String> HOOK_KEYS = Set.of("after-create", "before-run", "after-run", "before-remove");
    private static final Mustache.Compiler COMPILER = Mustache.compiler().escapeHTML(false);

    /**
     * Разбирает текст файла; отсутствующие ключи берутся из {@code defaults}. Шаблон проверяется на синтаксис сразу.
     *
     * @throws WorkflowException если файл некорректен
     */
    public static WorkflowConfig parse(String text, WorkflowConfig defaults) {
        String normalized = text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        String front = null;
        int bodyStart = 0;
        if (lines[0].stripTrailing().equals(DELIMITER)) {
            int close = -1;
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].stripTrailing().equals(DELIMITER)) {
                    close = i;
                    break;
                }
            }
            if (close < 0) {
                throw new WorkflowException("front matter is not closed with '---'");
            }
            front = String.join("\n", Arrays.copyOfRange(lines, 1, close));
            bodyStart = close + 1;
        }
        String body = String.join("\n", Arrays.copyOfRange(lines, bodyStart, lines.length)).strip();
        Map<String, Object> map = Objects.isNull(front) || front.isBlank() ? Map.of() : load(front);
        for (String key : map.keySet()) {
            if (!ROOT_KEYS.contains(key)) {
                throw new WorkflowException("unknown key '" + key + "'");
            }
        }
        String template = body.isEmpty() ? defaults.promptTemplate() : body;
        compile(template);
        String reviewTemplate = optionalString(map, "review-prompt", defaults.reviewPromptTemplate());
        compile(reviewTemplate);
        return new WorkflowConfig(
                string(map, "default-agent", defaults.defaultAgent()),
                positiveInt(map, "max-concurrent", defaults.maxConcurrent()),
                duration(map, "idle-timeout", defaults.idleTimeout()),
                duration(map, "hook-timeout", defaults.hookTimeout()),
                hooks(map.get("hooks"), defaults.hooks()),
                activeStatuses(map, defaults.activeStatuses()),
                retry(map.get("retry"), defaults.retry()),
                template,
                reviewTemplate,
                reviewMaxRounds(map.get("review"), defaults.reviewMaxRounds()),
                optionalString(map, "review-agent", defaults.reviewAgent()),
                optionalString(map, "review-model", defaults.reviewModel()));
    }

    /**
     * Подставляет значения в шаблон; неизвестная переменная — ошибка, HTML не экранируется.
     */
    public static String render(String template, Map<String, Object> context) {
        try {
            return compile(template).execute(context);
        } catch (MustacheException e) {
            throw new WorkflowException("cannot render prompt template: " + e.getMessage());
        }
    }

    private static Template compile(String template) {
        try {
            return COMPILER.compile(template);
        } catch (MustacheException e) {
            throw new WorkflowException("invalid prompt template: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> load(String front) {
        try {
            Object loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(front);
            if (Objects.isNull(loaded)) {
                return Map.of();
            }
            if (!(loaded instanceof Map<?, ?>)) {
                throw new WorkflowException("front matter must be a mapping");
            }
            return (Map<String, Object>) loaded;
        } catch (YAMLException e) {
            throw new WorkflowException("invalid YAML: " + e.getMessage());
        }
    }

    private static String string(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        if (Objects.isNull(value)) {
            return fallback;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            throw new WorkflowException("'" + key + "' must not be empty");
        }
        return text;
    }

    private static String optionalString(Map<String, Object> map, String key, String fallback) {
        return map.containsKey(key) ? string(map, key, fallback) : fallback;
    }

    private static int reviewMaxRounds(Object raw, int fallback) {
        if (Objects.isNull(raw)) {
            return fallback;
        }
        if (!(raw instanceof Map<?, ?> source)) {
            throw new WorkflowException("review must be a mapping");
        }
        Map<String, Object> map = new java.util.HashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (!REVIEW_KEYS.contains(key)) {
                throw new WorkflowException("unknown key '" + key + "' in review");
            }
            map.put(key, entry.getValue());
        }
        return positiveInt(map, "max-rounds", fallback);
    }

    private static int positiveInt(Map<String, Object> map, String key, int fallback) {
        Object value = map.get(key);
        if (Objects.isNull(value)) {
            return fallback;
        }
        if (!(value instanceof Integer number) || number <= 0) {
            throw new WorkflowException("'" + key + "' must be a positive integer");
        }
        return number;
    }

    private static Duration duration(Map<String, Object> map, String key, Duration fallback) {
        Object value = map.get(key);
        if (Objects.isNull(value)) {
            return fallback;
        }
        Duration parsed;
        try {
            parsed = DurationStyle.detectAndParse(String.valueOf(value));
        } catch (IllegalArgumentException e) {
            throw new WorkflowException("'" + key + "' is not a duration: " + value);
        }
        if (parsed.isZero() || parsed.isNegative()) {
            throw new WorkflowException("'" + key + "' must be positive");
        }
        return parsed;
    }

    private static Set<TaskStatus> activeStatuses(Map<String, Object> map, Set<TaskStatus> fallback) {
        Object value = map.get("active-statuses");
        if (Objects.isNull(value)) {
            return fallback;
        }
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw new WorkflowException("'active-statuses' must be a non-empty list of task statuses");
        }
        EnumSet<TaskStatus> result = EnumSet.noneOf(TaskStatus.class);
        for (Object item : list) {
            try {
                result.add(TaskStatus.valueOf(String.valueOf(item).trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new WorkflowException("unknown task status '" + item + "' in 'active-statuses'");
            }
        }
        return result;
    }

    private static RetryPolicy retry(Object raw, RetryPolicy defaults) {
        if (Objects.isNull(raw)) {
            return defaults;
        }
        if (!(raw instanceof Map<?, ?> source)) {
            throw new WorkflowException("retry must be a mapping");
        }
        Map<String, Object> map = new java.util.HashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (!RETRY_KEYS.contains(key)) {
                throw new WorkflowException("unknown key  + key +  in retry");
            }
            map.put(key, entry.getValue());
        }
        RetryPolicy result = new RetryPolicy(positiveInt(map, "max-attempts", defaults.maxAttempts()),
                duration(map, "backoff", defaults.backoff()), duration(map, "max-backoff", defaults.maxBackoff()));
        if (result.maxBackoff().compareTo(result.backoff()) < 0) {
            throw new WorkflowException("max-backoff must not be less than backoff");
        }
        return result;
    }

    private static AppProperties.Hooks hooks(Object raw, AppProperties.Hooks defaults) {
        AppProperties.Hooks result = new AppProperties.Hooks();
        result.setAfterCreate(defaults.getAfterCreate());
        result.setBeforeRun(defaults.getBeforeRun());
        result.setAfterRun(defaults.getAfterRun());
        result.setBeforeRemove(defaults.getBeforeRemove());
        if (Objects.isNull(raw)) {
            return result;
        }
        if (!(raw instanceof Map<?, ?> map)) {
            throw new WorkflowException("'hooks' must be a mapping");
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (!HOOK_KEYS.contains(key)) {
                throw new WorkflowException("unknown hook '" + key + "'");
            }
            List<String> command = command(key, entry.getValue());
            switch (key) {
                case "after-create" -> result.setAfterCreate(command);
                case "before-run" -> result.setBeforeRun(command);
                case "after-run" -> result.setAfterRun(command);
                default -> result.setBeforeRemove(command);
            }
        }
        return result;
    }

    private static List<String> command(String key, Object value) {
        if (Objects.isNull(value)) {
            return List.of();
        }
        if (!(value instanceof List<?> list)) {
            throw new WorkflowException("hook '" + key + "' must be a list of arguments");
        }
        return list.stream().map(String::valueOf).toList();
    }
}
