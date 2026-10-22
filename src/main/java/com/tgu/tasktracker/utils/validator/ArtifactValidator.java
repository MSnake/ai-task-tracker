package com.tgu.tasktracker.utils.validator;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Проверка артефактов выполнения задачи: файлов и ссылок.
 */
@Component
@RequiredArgsConstructor
public class ArtifactValidator {

    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_URL_LENGTH = 2048;

    /** Расширения, которые можно открыть в браузере без скачивания, и их безопасный тип содержимого. */
    private static final Map<String, String> VIEWABLE_TYPES = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"), Map.entry("png", "image/png"),
            Map.entry("gif", "image/gif"), Map.entry("webp", "image/webp"), Map.entry("pdf", "application/pdf"),
            Map.entry("txt", "text/plain; charset=utf-8"), Map.entry("md", "text/plain; charset=utf-8"),
            Map.entry("json", "text/plain; charset=utf-8"));

    private final AppProperties properties;

    /**
     * Проверяет файл: имя, расширение из белого списка, непустое содержимое и размер.
     */
    public void validateFile(String fileName, byte[] data) {
        AppProperties.Artifact limits = properties.getArtifact();
        if (!StringUtils.hasText(fileName)) {
            throw new ValidationException("File name is required", "Не указано имя файла");
        }
        if (fileName.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("File name is too long: " + fileName.length(), "Слишком длинное имя файла");
        }
        String extension = extension(fileName);
        if (!limits.getAllowedExtensions().contains(extension)) {
            throw new ValidationException("Unsupported file extension: " + extension,
                    "Неподдерживаемый тип файла. Допустимы: " + String.join(", ", limits.getAllowedExtensions()));
        }
        if (Objects.isNull(data) || data.length == 0) {
            throw new ValidationException("File is empty", "Файл пуст");
        }
        if (data.length > limits.getMaxSizeBytes()) {
            throw new ValidationException("File is too large: " + data.length,
                    "Размер файла превышает " + limits.getMaxSizeBytes() / (1024 * 1024) + " МБ");
        }
    }

    /**
     * Проверяет ссылку: только абсолютные адреса http и https.
     */
    public void validateLink(String url, String name) {
        if (!StringUtils.hasText(url)) {
            throw new ValidationException("Link url is required", "Не указан адрес ссылки");
        }
        if (url.length() > MAX_URL_LENGTH) {
            throw new ValidationException("Link url is too long: " + url.length(), "Слишком длинный адрес ссылки");
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Invalid link url: " + url, "Некорректный адрес ссылки");
        }
        String scheme = Objects.isNull(uri.getScheme()) ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || !StringUtils.hasText(uri.getHost())) {
            throw new ValidationException("Only absolute http/https links are allowed: " + url,
                    "Допустимы только ссылки http и https");
        }
        if (Objects.nonNull(name) && name.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("Link name is too long: " + name.length(), "Слишком длинное название ссылки");
        }
    }

    /**
     * Тип содержимого для просмотра в браузере, определяется по расширению (а не по данным клиента);
     * {@code null}, если файл нельзя открыть без скачивания.
     */
    public static String viewContentType(String fileName) {
        return Objects.isNull(fileName) ? null : VIEWABLE_TYPES.get(extension(fileName));
    }

    /**
     * Расширение файла в нижнем регистре без точки; пустая строка, если расширения нет.
     */
    public static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
