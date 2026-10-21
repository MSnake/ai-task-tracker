# Инженерный калькулятор

Веб-калькулятор: вычисления на сервере (Java 21, Spring Boot 3.5, WebFlux, R2DBC, PostgreSQL, Liquibase),
интерфейс на ванильном HTML/CSS/JS. История вычислений хранится в БД и привязана к анонимной сессии
(cookie `CALC_SESSION`).

## Требования

- JDK 21
- PostgreSQL (запущен локально)

## База данных

Создайте две БД (схему создаёт Liquibase при старте приложения/тестов):

```sql
CREATE DATABASE calculator;
CREATE DATABASE calculator_test;
```

## Переменные окружения

| Переменная | Назначение | По умолчанию |
|---|---|---|
| `DB_R2DBC_URL` | R2DBC-URL приложения | `r2dbc:postgresql://localhost:5432/calculator` |
| `DB_JDBC_URL` | JDBC-URL (только для Liquibase) | `jdbc:postgresql://localhost:5432/calculator` |
| `DB_USER` | пользователь БД | `postgres` |
| `DB_PASSWORD` | пароль БД | пусто |
| `DB_TEST_R2DBC_URL` | R2DBC-URL для тестов (профиль `test`) | `r2dbc:postgresql://localhost:5432/calculator_test` |
| `DB_TEST_JDBC_URL` | JDBC-URL для тестов | `jdbc:postgresql://localhost:5432/calculator_test` |

Если PostgreSQL слушает нестандартный порт (например, 5433), укажите его в URL. Пароли в репозиторий не коммитятся.

Пример (bash):

```bash
export DB_R2DBC_URL=r2dbc:postgresql://localhost:5432/calculator
export DB_JDBC_URL=jdbc:postgresql://localhost:5432/calculator
export DB_USER=postgres
export DB_PASSWORD=...
export DB_TEST_R2DBC_URL=r2dbc:postgresql://localhost:5432/calculator_test
export DB_TEST_JDBC_URL=jdbc:postgresql://localhost:5432/calculator_test
```

## Запуск

```bash
./gradlew bootRun
```

Страница: <http://localhost:8080/>, документация API: <http://localhost:8080/swagger-ui.html>.

## Тесты

```bash
./gradlew test
```

Включает unit-тесты парсера/вычислителя, тесты контроллеров и сервисов, интеграционные тесты на локальном PostgreSQL
(`calculator_test`) и нагрузочный тест (50 RPS, p95 ≤ 30 мс после прогрева 200 запросов, замер на loopback).

## API

| Метод | Путь | Описание |
|---|---|---|
| `POST` | `/api/v1/calculation` | `{ "expression": "sin(30)+2^3", "angleUnit": "DEG" }` → `{ "result": "8.5", ... }` |
| `GET` | `/api/v1/history?limit=50` | последние записи текущей сессии, от новых к старым |
| `DELETE` | `/api/v1/history` | очистка истории текущей сессии (`204`) |

Ошибки: `400 { "error": "<код>", "message": "<текст>" }`, коды — `DIVISION_BY_ZERO`, `DOMAIN_ERROR`,
`SYNTAX_ERROR`, `INVALID_INPUT`.

Поддерживается: `+ − × ÷`, унарный минус, скобки, `%` (делить на 100), `^`, `!`, `mod`, `sqrt`, `root(x, n)`, `abs`,
`sin cos tan asin acos atan sinh cosh tanh ln log log2 exp floor ceil round`, константы `pi`, `e`.
Углы — DEG (по умолчанию) или RAD; результат округляется до 12 значащих цифр.
