package com.example.calculator.service.calculator.evaluator;

import java.util.ArrayList;
import java.util.List;

import com.example.calculator.dao.model.type.AngleUnit;
import com.example.calculator.exception.ErrorCode;
import com.example.calculator.exception.ImpossibleOperationException;
import com.example.calculator.exception.ValidationException;
import com.example.calculator.service.calculator.ResultFormatter;
import com.example.calculator.service.calculator.function.FunctionRegistry;
import com.example.calculator.service.calculator.parser.Token;
import com.example.calculator.service.calculator.parser.TokenType;
import com.example.calculator.service.calculator.parser.Tokenizer;

/**
 * Вычислитель выражений (рекурсивный спуск, вычисление на лету).
 * Не потокобезопасен — создаётся на каждое вычисление. К БД не обращается.
 *
 * <pre>
 * expr    = term (('+'|'-') term)*
 * term    = unary (('*'|'/'|'mod') unary)*
 * unary   = '-' unary | '+' unary | power
 * power   = postfix ('^' ('-'|'+')* power)?
 * postfix = primary ('!' | '%')*
 * primary = number | const | func '(' args ')' | '(' expr ')'
 * </pre>
 */
public final class ExpressionEvaluator {

    private final List<Token> tokens;
    private final AngleUnit unit;
    private int pos;

    private ExpressionEvaluator(List<Token> tokens, AngleUnit unit) {
        this.tokens = tokens;
        this.unit = unit;
    }

    /**
     * Вычисляет выражение и возвращает отформатированный результат.
     */
    public static String evaluate(String expression, AngleUnit unit) {
        if (expression == null || expression.isBlank()) {
            throw new ValidationException(ErrorCode.INVALID_INPUT, "Выражение пустое");
        }
        ExpressionEvaluator ev = new ExpressionEvaluator(Tokenizer.tokenize(expression),
                unit == null ? AngleUnit.DEG : unit);
        double v = ev.parseExpr();
        if (ev.peek().type() != TokenType.EOF) {
            throw ev.syntax("Неожиданный токен '" + ev.peek().text() + "'");
        }
        return ResultFormatter.format(v);
    }

    private double parseExpr() {
        double left = parseTerm();
        while (peek().type() == TokenType.PLUS || peek().type() == TokenType.MINUS) {
            boolean plus = next().type() == TokenType.PLUS;
            double right = parseTerm();
            left = finite(plus ? left + right : left - right);
        }
        return left;
    }

    private double parseTerm() {
        double left = parseUnary();
        while (true) {
            Token t = peek();
            if (t.type() == TokenType.STAR) {
                next();
                left = finite(left * parseUnary());
            } else if (t.type() == TokenType.SLASH) {
                next();
                double r = parseUnary();
                if (r == 0) {
                    throw FunctionRegistry.divisionByZero();
                }
                left = finite(left / r);
            } else if (t.type() == TokenType.IDENT && t.text().equals("mod")) {
                next();
                left = finite(FunctionRegistry.mod(left, parseUnary()));
            } else {
                return left;
            }
        }
    }

    private double parseUnary() {
        if (peek().type() == TokenType.MINUS) {
            next();
            return -parseUnary();
        }
        if (peek().type() == TokenType.PLUS) {
            next();
            return parseUnary();
        }
        return parsePower();
    }

    private double parsePower() {
        double base = parsePostfix();
        if (peek().type() == TokenType.CARET) {
            next();
            return pow(base, parseSignedPower());
        }
        return base;
    }

    private double parseSignedPower() {
        if (peek().type() == TokenType.MINUS) {
            next();
            return -parseSignedPower();
        }
        if (peek().type() == TokenType.PLUS) {
            next();
            return parseSignedPower();
        }
        return parsePower();
    }

    private double parsePostfix() {
        double v = parsePrimary();
        while (true) {
            if (peek().type() == TokenType.BANG) {
                next();
                v = FunctionRegistry.factorial(v);
            } else if (peek().type() == TokenType.PERCENT) {
                next();
                v = v / 100;
            } else {
                return v;
            }
        }
    }

    private double parsePrimary() {
        Token t = next();
        switch (t.type()) {
            case NUMBER:
                return finite(Double.parseDouble(t.text()));
            case LPAREN:
                double v = parseExpr();
                expect(TokenType.RPAREN, "Ожидалась закрывающая скобка");
                return v;
            case IDENT:
                return parseIdent(t);
            default:
                throw syntax(t.type() == TokenType.EOF
                        ? "Неожиданный конец выражения"
                        : "Неожиданный токен '" + t.text() + "'");
        }
    }

    private double parseIdent(Token t) {
        String name = t.text();
        if (FunctionRegistry.isFunction(name)) {
            expect(TokenType.LPAREN, "После имени функции '" + name + "' ожидалась '('");
            List<Double> args = new ArrayList<>();
            args.add(parseExpr());
            while (peek().type() == TokenType.COMMA) {
                next();
                args.add(parseExpr());
            }
            expect(TokenType.RPAREN, "Ожидалась закрывающая скобка");
            if (args.size() != FunctionRegistry.arity(name)) {
                throw syntax("Функция '" + name + "' принимает аргументов: " + FunctionRegistry.arity(name));
            }
            double[] a = args.stream().mapToDouble(Double::doubleValue).toArray();
            return finite(FunctionRegistry.call(name, a, unit));
        }
        Double c = FunctionRegistry.constant(name);
        if (c != null) {
            return c;
        }
        throw syntax("Неизвестный идентификатор '" + name + "'");
    }

    private static double pow(double base, double exp) {
        if (base == 0 && exp < 0) {
            throw FunctionRegistry.divisionByZero();
        }
        double r = Math.pow(base, exp);
        if (Double.isNaN(r)) {
            throw new ImpossibleOperationException(ErrorCode.DOMAIN_ERROR, "Степень не определена");
        }
        return finite(r);
    }

    private static double finite(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            throw new ImpossibleOperationException(ErrorCode.DOMAIN_ERROR,
                    "Результат не является конечным числом");
        }
        return v;
    }

    private Token peek() {
        return tokens.get(pos);
    }

    private Token next() {
        Token t = tokens.get(pos);
        if (t.type() != TokenType.EOF) {
            pos++;
        }
        return t;
    }

    private void expect(TokenType type, String message) {
        if (peek().type() != type) {
            throw syntax(message);
        }
        next();
    }

    private ValidationException syntax(String message) {
        return new ValidationException(ErrorCode.SYNTAX_ERROR,
                message + " (позиция " + (peek().position() + 1) + ")");
    }
}
