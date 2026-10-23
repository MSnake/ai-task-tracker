package com.tgu.tasktracker.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.utils.validator.TaskValidator;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Модели LLM, доступные агентам: список получается командой агента (или берётся из конфигурации) и кэшируется,
 * модель по умолчанию читается из настроек самого агента.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentModelService {

    private static final Pattern ANSI = Pattern.compile("\u001B\\[[0-9;?]*[A-Za-z]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS, JsonReadFeature.ALLOW_TRAILING_COMMA).build();

    private final AppProperties properties;
    private final AgentLaunchService launchService;
    private final AgentProcessStarter processStarter;

    /** Кэш списков моделей: ключ — идентификатор агента. */
    private final Map<String, CachedModels> cache = new ConcurrentHashMap<>();

    /**
     * Модели установленного локально агента; неизвестный или не установленный агент — {@link NotFoundException}.
     */
    public Mono<AgentModels> getModels(String agentId) {
        return launchService.listAvailable()
                .flatMap(available -> available.stream().filter(profile -> profile.getId().equals(agentId)).findFirst()
                        .map(Mono::just)
                        .orElseGet(() -> Mono.error(new NotFoundException("Agent is not available: " + agentId,
                                "Агент не найден среди установленных: " + agentId))))
                .flatMap(profile -> Mono.fromCallable(() -> loadModels(profile))
                        .subscribeOn(Schedulers.boundedElastic()));
    }

    private AgentModels loadModels(AppProperties.Profile profile) {
        List<String> models = cachedList(profile);
        String defaultModel = readDefaultModel(profile);
        if (Objects.nonNull(defaultModel) && !models.contains(defaultModel)) {
            List<String> withDefault = new ArrayList<>(models.size() + 1);
            withDefault.add(defaultModel);
            withDefault.addAll(models);
            models = withDefault;
        }
        return new AgentModels(models, defaultModel);
    }

    private List<String> cachedList(AppProperties.Profile profile) {
        CachedModels cached = cache.get(profile.getId());
        if (Objects.nonNull(cached)
                && cached.loadedAt().plus(properties.getAgent().getModelsCacheTtl()).isAfter(Instant.now())) {
            return cached.models();
        }
        if (profile.getModelsCommand().isEmpty()) {
            return filterValid(profile.getModels());
        }
        try {
            String output = processStarter.capture(profile.getModelsCommand(), properties.getAgent().getModelsTimeout());
            List<String> models = parseModels(output, profile.getModelsFormat());
            cache.put(profile.getId(), new CachedModels(models, Instant.now()));
            log.debug("Получен список моделей агента {}: {}", profile.getId(), models.size());
            return models;
        } catch (IOException e) {
            log.warn("Не удалось получить список моделей агента {}: {}", profile.getId(), e.getMessage());
            return Objects.nonNull(cached) ? cached.models() : filterValid(profile.getModels());
        }
    }

    /**
     * Разбор вывода команды списка моделей; строки, не похожие на идентификатор модели, отбрасываются.
     */
    static List<String> parseModels(String output, AppProperties.ModelsFormat format) {
        List<String> lines = ANSI.matcher(output).replaceAll("").lines().map(String::strip)
                .filter(StringUtils::hasText).toList();
        List<String> candidates = new ArrayList<>();
        if (format == AppProperties.ModelsFormat.TABLE) {
            for (String line : lines.stream().skip(1).toList()) {
                String[] columns = WHITESPACE.split(line);
                if (columns.length >= 2) {
                    candidates.add(columns[0] + "/" + columns[1]);
                }
            }
        } else {
            candidates.addAll(lines);
        }
        return filterValid(candidates);
    }

    private static List<String> filterValid(List<String> candidates) {
        return new ArrayList<>(new LinkedHashSet<>(candidates.stream()
                .filter(candidate -> candidate.matches(TaskValidator.AGENT_MODEL_PATTERN)).toList()));
    }

    /**
     * Модель агента по умолчанию: явная из конфигурации, иначе из JSON-файла настроек агента; иначе {@code null}.
     */
    private String readDefaultModel(AppProperties.Profile profile) {
        String model = profile.getDefaultModel();
        if (!StringUtils.hasText(model) && StringUtils.hasText(profile.getDefaultModelFile())
                && !profile.getDefaultModelFields().isEmpty()) {
            model = readFromFile(profile);
        }
        return StringUtils.hasText(model) && model.matches(TaskValidator.AGENT_MODEL_PATTERN) ? model : null;
    }

    private String readFromFile(AppProperties.Profile profile) {
        String file = profile.getDefaultModelFile();
        Path path = Path.of(file.startsWith("~") ? System.getProperty("user.home") + file.substring(1) : file);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            JsonNode root = JSON.readTree(path.toFile());
            List<String> parts = new ArrayList<>();
            for (String field : profile.getDefaultModelFields()) {
                JsonNode value = root.path(field);
                if (!value.isTextual() || !StringUtils.hasText(value.asText())) {
                    return null;
                }
                parts.add(value.asText());
            }
            return String.join("/", parts);
        } catch (IOException | RuntimeException e) {
            log.warn("Не удалось прочитать модель по умолчанию агента {} из {}: {}", profile.getId(), path, e.getMessage());
            return null;
        }
    }

    private record CachedModels(List<String> models, Instant loadedAt) {
    }
}
