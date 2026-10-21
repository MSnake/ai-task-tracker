package com.tgu.tasktracker.utils.validator;

/**
 * Загружаемая картинка-иконка.
 */
public record IconPayload(String contentType, byte[] data) {
}
