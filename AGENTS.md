# AGENTS.md: инструкция для ИИ-агентов, разрабатывающих проект

Трекер задач для ИИ-агентов: канбан-доска (React) и backend (Spring WebFlux) со встроенным MCP-сервером. Подробности — в `README.md`,
спецификация — `docs/specification/ai-task-tracker-spec.md`, план развития — `docs/symphony-roadmap.md`.
Не путать с `agent-template/AGENTS.md`: тот файл копируется в каталоги задач для агентов, которые *выполняют* задачи через трекер.

## Стек

- Backend: Java 21, Gradle (Groovy), Spring Boot 3.5.x, WebFlux, R2DBC (PostgreSQL), Liquibase, Lombok, MapStruct, Spring AI MCP Server, Jackson, springdoc.
- Frontend (`frontend/`): React + TypeScript + Vite, `@dnd-kit/core`, TanStack Query, Vitest.
- Тесты: JUnit 5, Mockito (`@MockitoBean`), `reactor-test` (`StepVerifier`), `WebTestClient`, Testcontainers (нужен Docker, иначе пропускаются).
- Кодировка UTF-8. Комментарии, Javadoc, логи и пользовательские сообщения — на русском; `message` исключений — на английском.

## Команды

```bash
./gradlew test                    # backend: тесты
./gradlew bootRun                 # backend: http://localhost:8080 (нужен PostgreSQL и DB_PASSWORD)
cd frontend && npm test           # frontend: Vitest
cd frontend && npm run build      # frontend: tsc + сборка
```

## Структура (`com.tgu.tasktracker`)

`controller` (тонкие REST-контроллеры) → `service` (бизнес-логика; `service/entity` — CRUD-сервисы; `service/workflow` — `WORKFLOW.md`) →
`dao` (`model/entity|json|type`, `repository`, `converter`); `mapper` (MapStruct), `model/request|response`, `exception`, `config`, `utils`, `mcp`.
Зависимости только сверху вниз. Entity наружу не отдаются; сервисы работают с entity, не с DTO.

## Правила кода

- Реактивный стек: **никаких `block()`, `Thread.sleep` и блокирующего I/O в цепочках** (файлы и процессы — на `boundedElastic`). Запись — под `@Transactional`.
  Контекст запроса — Reactor Context, не `ThreadLocal`.
- Внедрение зависимостей только через конструктор (`@RequiredArgsConstructor`, `private final`).
- Ошибки: иерархия от `TrackerException` (`NotFoundException`, `BadRequestException`, `ValidationException`, `ImpossibleOperationException`);
  в цепочке — `Mono.error(...)`, HTTP-маппинг только в `GlobalExceptionHandler`.
- Entity: `BaseEntity`, `@Table`/`@Column` в `snake_case`, обёртки вместо примитивов, время — `Instant` (в БД `bigint`). Enum и JSON хранятся строкой/JSONB
  с парой converters, зарегистрированных в `DatabaseConfig`.
- DTO: отдельные Request/Response-классы с `@Schema`. Мапперы — `@Mapper(componentModel = "spring")`.
- Схема БД — только Liquibase (`db/changelog/init/changelog-<N.M>-...xml`): один changeSet на таблицу, `<comment>`, `remarks`, `<rollback>`.
  **Применённые changeSet не править — добавлять новые.**
- Конфигурация — `@ConfigurationProperties` (`app.*`) и `application.yml`; секреты в код не коммитить. Политика агентов — в `WORKFLOW.md`.
- Стиль: отступ 4 пробела, импорты без `*`, неиспользуемые удалять, мёртвый закомментированный код не добавлять, логи с `{}` на русском.
- Команды агентов и хуки выполняются **без shell** (список аргументов); пользовательский ввод в команду не подставлять.

## Тесты

- Зеркальная структура `src/test/java/...`, `@DisplayName` на русском, группировка `@Nested`, методы `testOk`, `testXxx`.
- Любая новая логика или эндпоинт — с тестами на успех и ошибку. Сначала тест, увидеть падение, затем реализация.
- Контроллеры — `@WebFluxTest` + `@MockitoBean`; сервисы — `StepVerifier`.
- Перед тем как сообщить «готово», запустите `./gradlew test` (и `npm test` при изменениях frontend) и прочитайте результат.

## Git

Короткие английские сообщения в повелительном наклонении: `Add …`, `Fix …`. Работайте в ветке, не в `trunk`. `*.bak`, `build/`, `logs/`,
`workspaces/`, `.superpowers/` в репозиторий не попадают.

## Не делать без явной просьбы

- Не добавлять аутентификацию, новые фреймворки и зависимости «на всякий случай».
- Не менять формат `WORKFLOW.md` и публичные REST/MCP-контракты без обновления `README.md`, `docs/agent-guide.md` и спецификации.
- Не запускать агентов и не трогать `workspaces/` и `logs/` (там данные запусков).
