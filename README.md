# Трекер задач для ИИ-агентов

Канбан-доска для задач, которые выполняют ИИ-агенты. Человек работает в веб-интерфейсе, агент — через MCP-сервер,
встроенный в backend. Журнал вопросов-ответов хранит вопросы агента и уточнения человека.

> **Безопасность.** Аутентификации и авторизации нет: API (`/api/v1/...`) и MCP (`/mcp`) открыты.
> Запускайте приложение только локально или в доверенной сети.

## Состав

- `src/` — backend: Java 21, Spring Boot 3.5 (WebFlux), R2DBC + PostgreSQL, Liquibase, MapStruct, Spring AI MCP Server.
- `frontend/` — React + TypeScript + Vite, `@dnd-kit/core`, TanStack Query.
- `docs/agent-guide.md` — инструкция для агентов (подключение к MCP, алгоритм вопроса человеку).
- `docker-compose.yml` — PostgreSQL для локального запуска.

## Запуск

```bash
# 1. База данных (пароль задаётся переменной окружения, в репозиторий он не попадает)
export DB_PASSWORD=<пароль>
docker compose up -d postgres

# 2. Backend: http://localhost:8080 (миграции Liquibase применяются при старте)
./gradlew bootRun

# 3. Frontend: http://localhost:5173 (запросы /api проксируются на backend)
cd frontend && npm ci && npm run dev
```

Переменные окружения backend: `DB_PASSWORD` (обязательна), `DB_USER` (по умолчанию `tasktracker`),
`DB_R2DBC_URL`, `DB_JDBC_URL` (по умолчанию `localhost:5432/tasktracker`).
Настройки приложения — в `application.yml` под префиксом `app` (CORS, лимиты иконки).

Документация API: <http://localhost:8080/swagger-ui.html>, схема — `/v3/api-docs`.

## Подключение агента к MCP

Endpoint: `http://localhost:8080/mcp` (Streamable HTTP). Например, для Claude Code:

```bash
claude mcp add --transport http task-tracker http://localhost:8080/mcp
```

Инструменты, метка Manual и алгоритм «вопрос человеку» (вопрос → сразу `Revision` → `wait_for_answer`) — в [docs/agent-guide.md](docs/agent-guide.md).

## Проверка

```bash
./gradlew build            # backend: сборка и тесты (интеграционный тест требует Docker, иначе пропускается)
cd frontend && npm test    # frontend: Vitest
cd frontend && npm run build
```

## Заметки по реализации

- Дедлайн передаётся как момент ISO-8601 (дата — начало дня UTC), в интерфейсе показывается дата `дд.мм.гггг`.
- Картинка-иконка хранится в БД (`bytea`, ≤ 1 МБ, png/jpg/webp/svg); списки и карточка загружаются без бинарных данных,
  картинка отдаётся отдельно: `GET /api/v1/task/{id}/icon`.
- MCP-инструменты — `@Tool`-методы `TaskMcpTools`. Spring AI вызывает их синхронно на потоке `boundedElastic`,
  поэтому ожидание реактивной цепочки (`block()`) допущено только на этой границе.
- `ask_question` сам переводит задачу в `Revision`; `wait_for_answer` ожидает ответ (из UI или `record_answer`) до 50 с за вызов.
- Метка Manual: агентам запрещено брать такие задачи (проверка в MCP-инструментах).
