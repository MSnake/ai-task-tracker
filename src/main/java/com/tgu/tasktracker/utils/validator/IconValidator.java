package com.tgu.tasktracker.utils.validator;

import java.util.Locale;
import java.util.Objects;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * Проверка загружаемой иконки: тип содержимого и размер.
 */
@Component
@RequiredArgsConstructor
public class IconValidator implements DefaultPayloadValidator<IconPayload> {

    private final AppProperties properties;

    @Override
    public void validate(IconPayload payload) {
        AppProperties.Icon limits = properties.getIcon();
        String contentType = Objects.isNull(payload.contentType()) ? null
                : payload.contentType().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(contentType) || !limits.getAllowedContentTypes().contains(contentType)) {
            throw new ValidationException("Unsupported icon content type: " + contentType,
                    "Неподдерживаемый тип файла. Допустимы png, jpg, webp и svg");
        }
        if (Objects.isNull(payload.data()) || payload.data().length == 0) {
            throw new ValidationException("Icon file is empty", "Файл иконки пуст");
        }
        if (payload.data().length > limits.getMaxSizeBytes()) {
            throw new ValidationException("Icon is too large: " + payload.data().length,
                    "Размер файла превышает " + limits.getMaxSizeBytes() / (1024 * 1024) + " МБ");
        }
    }

    /**
     * Проверка эмодзи-иконки: не пустая и не длиннее лимита.
     */
    public void validateEmoji(String emoji) {
        if (!StringUtils.hasText(emoji)) {
            throw new ValidationException("Emoji is required", "Эмодзи не указано");
        }
        if (emoji.length() > properties.getIcon().getMaxEmojiLength()) {
            throw new ValidationException("Emoji is too long: " + emoji.length(), "Слишком длинное значение эмодзи");
        }
    }
}
