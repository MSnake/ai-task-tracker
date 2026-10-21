package com.example.calculator.service.calculator.parser;

import java.util.ArrayList;
import java.util.List;

import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ValidationException;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Разбивает выражение на лексемы.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Tokenizer {

    public static List<Token> tokenize(String s) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (Character.isDigit(c) || c == '.') {
                int start = i;
                boolean dot = false;
                boolean digits = false;
                while (i < n && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) {
                    if (s.charAt(i) == '.') {
                        if (dot) {
                            throw syntax("Некорректное число", start);
                        }
                        dot = true;
                    } else {
                        digits = true;
                    }
                    i++;
                }
                if (!digits) {
                    throw syntax("Некорректное число", start);
                }
                tokens.add(new Token(TokenType.NUMBER, s.substring(start, i), start));
            } else if (Character.isLetter(c)) {
                int start = i;
                while (i < n && Character.isLetterOrDigit(s.charAt(i))) {
                    i++;
                }
                tokens.add(new Token(TokenType.IDENT, s.substring(start, i).toLowerCase(), start));
            } else {
                TokenType type = switch (c) {
                    case '+' -> TokenType.PLUS;
                    case '-', '\u2212' -> TokenType.MINUS;
                    case '*', '\u00d7' -> TokenType.STAR;
                    case '/', '\u00f7' -> TokenType.SLASH;
                    case '^' -> TokenType.CARET;
                    case '!' -> TokenType.BANG;
                    case '%' -> TokenType.PERCENT;
                    case '(' -> TokenType.LPAREN;
                    case ')' -> TokenType.RPAREN;
                    case ',' -> TokenType.COMMA;
                    default -> throw syntax("Недопустимый символ '" + c + "'", i);
                };
                tokens.add(new Token(type, String.valueOf(c), i));
                i++;
            }
        }
        tokens.add(new Token(TokenType.EOF, "", n));
        return tokens;
    }

    private static ValidationException syntax(String message, int pos) {
        return new ValidationException(ErrorCode.SYNTAX_ERROR, message + " (позиция " + (pos + 1) + ")");
    }
}
