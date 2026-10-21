package com.example.calculator.service.calculator.parser;

/**
 * Лексема выражения.
 *
 * @param type     тип
 * @param text     исходный текст (для идентификаторов — в нижнем регистре)
 * @param position позиция в выражении (с нуля)
 */
public record Token(TokenType type, String text, int position) {
}
