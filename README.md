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

## Запуск агентов из интерфейса

Кнопка с картинкой над доской запускает агента для всех задач без метки Manual, кнопка в карточке — для одной задачи.
Сервер выполняет внешнюю команду выбранного агента без shell (`{prompt}` — задание агенту), вывод пишется в `logs/agent/`.
Известные агенты (`pi`, `opencode`, `claude`, `codex`) описаны в `app.agent.profiles`; доступны те, чей исполняемый файл найден в PATH
(на Windows `pi` → `pi.cmd` подбирается автоматически). Агент по умолчанию — `app.agent.default-id` (`pi`), а если его нет — первый
доступный. В открытой карточке задачи агента можно выбрать (выбор сохраняется в задаче), а в статусе Revision — сразу запустить.
В карточке задачи вместе с агентом выбирается модель LLM (`agentModel`, формат `provider/model`): список моделей агента — `GET /api/v1/agent/{id}/model`.
Если модель не выбрана, агент использует свою модель по умолчанию. Для каждого агента в `app.agent.profiles` задаются `model-args` (аргументы выбора модели,
вставляются перед заданием), `models-command` + `models-format` (`LINES`/`TABLE`) или статический `models`, а также `default-model-file` + `default-model-fields`
(модель по умолчанию из настроек агента, например `~/.pi/agent/settings.json`) или явный `default-model`: если модель в задаче не выбрана, он передаётся агенту явно. При смене агента модель сбрасывается на модель по умолчанию нового агента.
Убедитесь, что MCP-сервер `task-tracker` подключён к агенту. Список доступных: `GET /api/v1/agent`.
Отключить запуск: `APP_AGENT_ENABLED=false`. Запуск Manual-задач запрещён; пока агент для той же цели работает, повторный запуск отклоняется.

> Эти кнопки выполняют команду на сервере: не открывайте API в недоверенную сеть.

## Решение и вложения

В карточке задачи есть раздел «Решение» (Markdown) и «Вложения»: файлы (docx, txt, json, md, pdf, xlsx, jpg, png… до 10 МБ)
скачиваются, а картинки, pdf, txt, md и json можно открыть в новой вкладке без скачивания (кнопка «Открыть», у картинок — превью); ссылки http/https открываются в новой вкладке. Агенты пишут их через `set_solution`, `add_artifact`, `add_link`.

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
- Агент не может перевести задачу в `Done` — максимум `Checking`; в `Done` переводит только человек.
- Вложения-файлы можно открыть в браузере без скачивания (`GET /api/v1/task/{taskId}/artifact/{id}/view`): картинки, pdf, txt, md, json; остальные типы — только скачивание.
- Схема БД создаётся тремя changeSet (`task`, `task_question`, `task_artifact`); при переходе со старой схемы пересоздайте БД: `docker compose down -v`.
- Метка Manual: агентам запрещено брать такие задачи (проверка в MCP-инструментах).
- Иконка задачи по умолчанию зависит от метки: «AI и вопрос» для обычных задач, «человек и вопрос» для Manual. Правая панель называется «Ожидают ответа» (задачи в статусе `Revision`); колонки доски: Backlog, Analyse, InProgress, Checking, Done.
