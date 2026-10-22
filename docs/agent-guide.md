# Руководство для ИИ-агента: работа с трекером задач через MCP

Трекер хранит задачи, их статусы и журнал вопросов к человеку. Агент работает с ним через встроенный MCP-сервер,
человек — через веб-интерфейс (канбан-доска).

> Аутентификации нет: MCP и API открыты. Запускайте трекер локально или в доверенной сети.

## Подключение

MCP-сервер поднимается вместе с backend, транспорт — Streamable HTTP, endpoint — `/mcp`:

```
http://localhost:8080/mcp
```

```bash
# Claude Code
claude mcp add --transport http task-tracker http://localhost:8080/mcp
```

```json
// клиенты с JSON-конфигурацией (mcp.json)
{
  "mcpServers": {
    "task-tracker": { "type": "http", "url": "http://localhost:8080/mcp" }
  }
}
```

Проверка: `tools/list` должен вернуть 9 инструментов из таблицы ниже.

## Инструменты

| Инструмент | Параметры | Назначение |
|---|---|---|
| `list_tasks` | `status?` | Список задач со счётчиками вопросов и меткой `manual` |
| `get_task` | `taskId` | Задача с журналом вопросов и ответов |
| `create_task` | `title`, `description?`, `dueDate?` | Создать задачу в `BACKLOG` (без метки Manual) |
| `update_task` | `taskId`, `title?`, `description?`, `dueDate?` | Изменить только переданные поля |
| `move_task` | `taskId`, `status` | Перевести в любой статус |
| `ask_question` | `taskId`, `text` | Записать вопрос и **сразу перевести задачу в `REVISION`**; возвращает `questionId` |
| `wait_for_answer` | `taskId`, `questionId`, `timeoutSeconds?` | Ждать ответ человека (до 50 с); `answered=true` + ответ, либо `answered=false` |
| `record_answer` | `taskId`, `questionId`, `answer` | Записать ответ человека, полученный в консоли |
| `get_unanswered_questions` | `taskId` | Вопросы без ответа |

Статусы: `BACKLOG`, `ANALYSE`, `DEVELOP`, `CHECKING`, `DONE`, `REVISION`. Переход между любыми статусами разрешён.
`dueDate` — `yyyy-MM-dd` (начало дня UTC) или момент ISO-8601.
Ошибки (неизвестная задача или вопрос, неверный статус, Manual-задача) возвращаются как ошибка инструмента (`isError: true`).

## Метка «Manual»

**Агенты не берут в работу задачи с меткой Manual.** Для такой задачи `update_task`, `move_task`, `ask_question` и
`record_answer` вернут ошибку; читать её (`list_tasks`, `get_task`) можно. Перед началом работы проверьте поле `manual`
и пропустите задачу, если оно `true`. Метку ставит и снимает человек в интерфейсе — при создании и на любом этапе.

## Рабочий цикл по задаче

1. `get_task(taskId)` — прочитать описание и **все уточнения** из журнала; убедиться, что `manual = false`.
2. `move_task(taskId, ANALYSE | DEVELOP | CHECKING)` — отражать этап работы.
3. При завершении — `move_task(taskId, DONE)`.

## Алгоритм «вопрос человеку»

1. Как только возник вопрос, **сразу** вызовите `ask_question(taskId, text)`: задача автоматически уходит в `REVISION`,
   вопрос сохраняется для человека. Запомните `questionId` и задайте тот же вопрос в консоли.
2. Вызывайте `wait_for_answer(taskId, questionId)`, пока не вернётся `answered=true`.
   - Человек ответил **в задаче** (на доске) — `wait_for_answer` вернёт ответ, продолжайте работу.
   - Человек ответил **в консоли** — вызовите `record_answer(taskId, questionId, answer)`: ответ запишется в задачу;
     продолжайте работу.
3. После ответа верните задачу в рабочий статус: `move_task(taskId, DEVELOP)` (или тот, в котором работали).

Таймаута ожидания нет: работу по задаче не продолжайте, пока вопрос без ответа.

```
get_task            -> описание, manual=false
move_task DEVELOP
ask_question        -> задача в REVISION, { "questionId": "…" }
wait_for_answer     -> answered=false … answered=true, answer="…"
move_task DEVELOP
```

## Рекомендации

- Один вопрос — один вызов `ask_question`; текст должен совпадать с заданным в консоли.
- Не дублируйте вопросы: после перезапуска проверьте `get_unanswered_questions`.
- Не придумывайте ответы за человека: `record_answer` — только для реальных ответов.

## Кодировка

Тело запросов — только UTF-8. Если вы вызываете API из консоли Windows (например, `curl -d`), русский текст может
испортиться: сервер отклонит текст с символами `U+FFFD` (422). Передавайте тело из UTF-8 файла
(`curl --data-binary @body.json`). MCP-клиенты кодировку выставляют сами.
