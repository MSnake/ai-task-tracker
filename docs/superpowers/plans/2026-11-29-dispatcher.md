# Диспетчер: опрос и автозапуск — план реализации

> **Для агентов-исполнителей:** ОБЯЗАТЕЛЬНЫЙ SUB-SKILL: используйте superpowers:subagent-driven-development (рекомендуется) или superpowers:executing-plans. Шаги — чекбоксы (`- [ ]`).

**Цель:** фоновый диспетчер сам запускает агентов на готовые задачи, не зацикливается и работает на нескольких экземплярах backend под ShedLock.

**Архитектура:** `@Scheduled`-тик `AgentDispatcher` (под `@SchedulerLock`) выбирает кандидатов через `TaskBoardService`, считает свободные слоты по `max-concurrent` и запускает их через существующий `AgentLaunchService.runForTask`. Правило «задача изменена после завершения последнего запуска» реализуется сравнением `task.last_modify_time` с `max(agent_run.finished_at)`; миграций для него нет.

**Стек:** Spring Boot 3.5 WebFlux + R2DBC, ShedLock (`shedlock-spring`, `shedlock-provider-jdbc-template`), Liquibase, React + Vitest.

**Дизайн:** `docs/superpowers/specs/2026-11-29-dispatcher-design.md`

## Глобальные ограничения

- Автозапуск выключен по умолчанию: `app.agent.dispatcher.enabled=false`, интервал `PT30S` (`app.agent.dispatcher.interval`).
- Активные статусы по умолчанию `BACKLOG`, `ANALYSE`, `IN_PROGRESS`; ключ `active-statuses` в `WORKFLOW.md`. `CHECKING`, `REVISION`, `DONE` диспетчер не берёт.
- Порядок кандидатов: `due_date` по возрастанию (пустые в конце), затем `create_time`.
- Лимит — `WorkflowConfig.maxConcurrent` на все активные запуски (ручные тоже).
- Эндпоинты: `POST /api/v1/agent/run/stop-all`, `GET /api/v1/agent/dispatcher`.
- Поведение `runBatch` (кнопка) и `AgentRunWatchdog` не меняется; watchdog под ShedLock не ставится.
- Миграция ShedLock: `changelog-1.8-create_table-shedlock.xml` (один changeSet, `comment`, `remarks`, `rollback`); применённые changeSet не править.
- Код и тесты по `AGENTS.md`: без `block()`, DI через конструктор, логи на русском, `message` исключений на английском, тесты с `@DisplayName`, `@Nested`, `StepVerifier`. Сначала тест, увидеть падение.
- Работа в ветке `feature/dispatcher`; коммиты `Add …` / `Fix …`.

## Review Focus

- Агент изменил задачу во время запуска (`last_modify_time` < `finished_at`) — повторного запуска нет (Task 4).
- У задачи с прошлым запуском `lastModifyTime == null` — не кандидат (Task 4).
- Запуск остановлен кнопкой или `stop-all`, задачу не меняли — следующий тик её не берёт (Task 4, 5).
- `enabled=false` — тик не обращается ни к БД, ни к `AgentLaunchService` (Task 5).
- Невалидный `WORKFLOW.md` при старте — тик пропускается без исключения (Task 5).
- Гонка двух экземпляров за одну задачу (`ImpossibleOperationException` при регистрации) — не ошибка тика, остальные задачи запускаются (Task 5).
- Задача в `CHECKING`/`REVISION`/`DONE` или Manual — не кандидат (Task 4).
- `active-statuses` с неизвестным или пустым статусом в `WORKFLOW.md` — ошибка файла (Task 2).

---

### Task 1: ShedLock — зависимости, таблица, конфигурация

**Files:**
- Modify: `build.gradle` (новый блок `// ShedLock (блокировка плановых задач между экземплярами)`)
- Create: `src/main/resources/db/changelog/init/changelog-1.8-create_table-shedlock.xml`
- Modify: `src/main/resources/db/changelog/changelog-master.xml`
- Modify: `src/main/java/com/tgu/tasktracker/config/SchedulingConfig.java`
- Test: `src/test/java/com/tgu/tasktracker/TaskTrackerIntegrationTest.java`

**Interfaces:**
- Produces: бин `LockProvider` (JDBC, таблица `shedlock`, время БД — `usingDbTime()`), `@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")` на `SchedulingConfig`.

- [x] **Step 1: Тест `testShedlockTableCreated`** в `TaskTrackerIntegrationTest`: после старта контекста `select count(*) from shedlock` выполняется без ошибки (колонки `name`, `lock_until`, `locked_at`, `locked_by`).
- [x] **Step 2: Запустить** `./gradlew test --tests "*TaskTrackerIntegrationTest"` — FAIL (таблицы нет). Без Docker тест пропускается: в этом случае проверить changeSet чтением XML по образцу `changelog-1.5` и отметить в отчёте.
- [x] **Step 3: Добавить** `net.javacrumbs.shedlock:shedlock-spring` и `shedlock-provider-jdbc-template` (актуальная 6.x, версия переменной в `build.gradle`), changeSet таблицы (`name varchar(64)` PK, `lock_until`, `locked_at` — `timestamp`, `locked_by varchar(255)`; `remarks` на колонках; `rollback` — dropTable), include в `changelog-master.xml`.
- [x] **Step 4: В `SchedulingConfig`** добавить `@EnableSchedulerLock` и бин `LockProvider lockProvider(DataSource dataSource)` на `JdbcTemplateLockProvider` с `usingDbTime()`.
- [x] **Step 5: Запустить** `./gradlew test` — PASS целиком (контекст поднимается).
- [x] **Step 6: Commit** `Add ShedLock dependencies, table and config`.

---

### Task 2: `active-statuses` в `WORKFLOW.md`

**Files:**
- Modify: `service/workflow/WorkflowConfig.java`, `WorkflowParser.java`, `WorkflowService.java:130`
- Modify: `WORKFLOW.md` (корень)
- Test: `service/workflow/WorkflowParserTest.java`, `WorkflowServiceTest.java`

**Interfaces:**
- Produces: `WorkflowConfig(String defaultAgent, int maxConcurrent, Duration idleTimeout, Duration hookTimeout, AppProperties.Hooks hooks, Set<TaskStatus> activeStatuses, String promptTemplate)` — `activeStatuses` перед `promptTemplate`; `WorkflowService.DEFAULT_ACTIVE_STATUSES` = `EnumSet.of(BACKLOG, ANALYSE, IN_PROGRESS)` (не изменяемый набор).

- [x] **Step 1: Тесты в `WorkflowParserTest`:** `testActiveStatusesDefault` (нет ключа → значение `defaults`), `testActiveStatusesParsed` (`active-statuses: [BACKLOG, ANALYSE]` → ровно эти два), `testActiveStatusesUnknownFails` (`[TODO]` → `WorkflowException`, сообщение содержит `TODO`), `testActiveStatusesEmptyFails` (`[]` → `WorkflowException`). Обновить фабрику `defaults` под новую сигнатуру.
- [x] **Step 2: Запустить** `./gradlew test --tests "*WorkflowParserTest"` — FAIL (компиляция/ключ неизвестен).
- [x] **Step 3: Реализовать:** ключ `active-statuses` в `ROOT_KEYS`, разбор списка имён в `EnumSet<TaskStatus>` (регистр игнорируется, как у остальных ключей — следовать `string/duration`), значения по умолчанию в `WorkflowService` (строка 130).
- [x] **Step 4: Запустить** `./gradlew test --tests "*Workflow*"` — PASS.
- [x] **Step 5: В корневом `WORKFLOW.md`** добавить `active-statuses: [BACKLOG, ANALYSE, IN_PROGRESS]` с комментарием.
- [x] **Step 6: Commit** `Add active-statuses to WORKFLOW.md`.

---

### Task 3: Настройки диспетчера и время последнего завершения запуска

**Files:**
- Modify: `config/properties/AppProperties.java` (вложенный `Dispatcher` в `Agent`), `src/main/resources/application.yml`
- Modify: `dao/repository/AgentRunR2dbcRepository.java`, `service/entity/AgentRunEntityService.java`
- Create: `dao/model/projection/TaskLastRun.java`
- Test: `service/entity/AgentRunEntityServiceTest.java`

**Interfaces:**
- Produces: `AppProperties.Agent.getDispatcher()` → `Dispatcher { boolean enabled = false; Duration interval = Duration.ofSeconds(30); }`.
- Produces: `record TaskLastRun(UUID taskId, Long finishedAt)`; `AgentRunR2dbcRepository.findLastFinishedByTask(): Flux<TaskLastRun>` — `select task_id, max(finished_at) as finished_at from agent_run where task_id is not null and active = false and finished_at is not null group by task_id`.
- Produces: `AgentRunEntityService.lastFinishedByTask(): Mono<Map<UUID, Instant>>`.

- [x] **Step 1: Тесты в `AgentRunEntityServiceTest`:** `testLastFinishedByTaskOk` (репозиторий отдаёт две проекции → карта `taskId → Instant.ofEpochMilli`), `testLastFinishedByTaskEmpty` (пусто → пустая карта).
- [x] **Step 2: Запустить** `./gradlew test --tests "*AgentRunEntityServiceTest"` — FAIL.
- [x] **Step 3: Реализовать** проекцию, метод репозитория (`@Query`), метод сервиса (`collectMap`), `Dispatcher` в `AppProperties` с Javadoc, секцию `dispatcher` в `application.yml` (`enabled: false`, `interval: PT30S`) с комментарием.
- [x] **Step 4: Запустить** `./gradlew test --tests "*AgentRunEntityServiceTest"` — PASS.
- [x] **Step 5: Commit** `Add dispatcher properties and last finished run query`.

---

### Task 4: Отбор кандидатов диспетчера

**Files:**
- Modify: `service/TaskBoardService.java` (рядом с `listAgentCandidates`)
- Test: `service/TaskBoardServiceTest.java`

**Interfaces:**
- Consumes: `TaskEntityService.findAllLight(null)`.
- Produces: `Flux<TaskEntity> TaskBoardService.listDispatchCandidates(Set<TaskStatus> statuses, Map<UUID, Instant> lastFinished)`.

Правила: не Manual; `status ∈ statuses`; нет записи в `lastFinished` **или** `lastModifyTime != null && lastModifyTime.isAfter(finishedAt)`; порядок — `dueDate` (null в конце), затем `createTime`.

- [x] **Step 1: Тесты в `TaskBoardServiceTest` (`@Nested` «Кандидаты диспетчера»):** `testNeverRun` (без запусков — кандидат), `testModifiedAfterRun` (изменена позже → кандидат), `testNotModifiedSinceRun` (`lastModifyTime` раньше `finishedAt` → нет), `testModifiedEqualsFinished` (равенство → нет), `testNullLastModifyWithRun` (→ нет), `testWrongStatus` (`CHECKING`, `REVISION`, `DONE` → нет), `testManualExcluded`, `testOrder` (срок раньше → раньше; без срока → в конце; при равенстве — по `createTime`).
- [x] **Step 2: Запустить** `./gradlew test --tests "*TaskBoardServiceTest"` — FAIL.
- [x] **Step 3: Реализовать** метод; сортировка компаратором в сервисе (в `findAllLight` порядок уже по `create_time`, но не полагаться).
- [x] **Step 4: Запустить** `./gradlew test --tests "*TaskBoardServiceTest"` — PASS.
- [x] **Step 5: Commit** `Add dispatcher candidate selection`.

---

### Task 5: `AgentDispatcher`

**Files:**
- Create: `service/AgentDispatcher.java`
- Test: `service/AgentDispatcherTest.java`

**Interfaces:**
- Consumes: `TaskBoardService.listDispatchCandidates`, `AgentRunEntityService.findActive()` и `lastFinishedByTask()`, `AgentLaunchService.runForTask(UUID)`, `WorkflowService.current()`, `AppProperties`.
- Produces:
  - `@Scheduled(fixedDelayString = "${app.agent.dispatcher.interval:PT30S}") @SchedulerLock(name = "agentDispatcher", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S") void tick()` — подписывается на `dispatch()`, ошибку логирует;
  - `Mono<Integer> dispatch()` — число запущенных агентов;
  - `record Status(boolean enabled, Duration interval, Instant lastTickAt)`; `Status status()`.

Поведение `dispatch()`: `enabled=false` → `Mono.just(0)` без обращений; `workflowService.current()` бросает `ImpossibleOperationException` → warn в лог, `0`; свободные слоты = `maxConcurrent − active.size()`; из кандидатов исключаются задачи с активным запуском; запускаются первые `free` по порядку, последовательно или параллелизм ≤ 4; сбой одной задачи (в т.ч. `ImpossibleOperationException` гонки) → лог и продолжение; `lastTickAt` обновляется в каждом тике (`AtomicReference`). `lockAtLeastFor` из-за асинхронности держит блокировку примерно на интервал; значения констант в аннотации — на усмотрение исполнителя в рамках `lockAtLeastFor < interval < lockAtMostFor`.

- [x] **Step 1: Тесты `AgentDispatcherTest` (`@Nested` по сценариям):** `testDisabledDoesNothing` (ни одного вызова `boardService`/`runService`/`launchService`, результат 0), `testLaunchesUpToFreeSlots` (`maxConcurrent=3`, 1 активный, 5 кандидатов → `runForTask` для первых двух в порядке кандидатов, результат 2), `testSkipsBusyTasks` (задача с активным запуском не запускается), `testNoFreeSlots` (результат 0, запусков нет), `testOneFailureDoesNotStopOthers` (первый `runForTask` → `Mono.error(ImpossibleOperationException)`, остальные запущены, `dispatch()` завершается без ошибки, результат = число успешных), `testInvalidWorkflowSkipsTick` (`current()` бросает → результат 0, запусков нет), `testRepositoryErrorPropagatesFromDispatchButNotTick` (`tick()` не бросает), `testStatusReportsLastTick`.
- [x] **Step 2: Запустить** `./gradlew test --tests "*AgentDispatcherTest"` — FAIL.
- [x] **Step 3: Реализовать** `AgentDispatcher` (`@Slf4j @Component @RequiredArgsConstructor`), логи на русском с `{}` (число кандидатов, слотов, запущено).
- [x] **Step 4: Запустить** `./gradlew test --tests "*AgentDispatcherTest"` — PASS, затем `./gradlew test` — PASS.
- [x] **Step 5: Commit** `Add agent dispatcher`.

---

### Task 6: `stop-all` и статус диспетчера (REST)

**Files:**
- Modify: `service/AgentRunService.java`, `controller/AgentRunController.java`, `controller/AgentController.java`
- Create: `model/response/AgentStopAllResponseDto.java`, `model/response/AgentDispatcherResponseDto.java`
- Test: `service/AgentRunServiceTest.java`, `controller/AgentRunControllerTest.java`, `controller/AgentControllerTest.java`

**Interfaces:**
- Consumes: `AgentRunService.stop(UUID)`, `AgentRunEntityService.findActive()`, `AgentDispatcher.status()`.
- Produces: `Mono<Integer> AgentRunService.stopAll()` — останавливает все активные запуски (ошибка одного не прерывает остальные), возвращает число остановленных/запрошенных; `POST /api/v1/agent/run/stop-all` → `AgentStopAllResponseDto { Integer stopped }`; `GET /api/v1/agent/dispatcher` → `AgentDispatcherResponseDto { Boolean enabled; String interval (ISO-8601); Instant lastTickAt }`. Оба DTO — `@Schema` на классе и полях (`@Getter @SuperBuilder @NoArgsConstructor @AllArgsConstructor`, `implements ResponseEntity`).

- [x] **Step 1: Тесты:** `AgentRunServiceTest.testStopAllOk` (3 активных → 3), `testStopAllNoActive` (→ 0), `testStopAllContinuesAfterFailure` (один `stop` падает → остальные остановлены, результат 2); `AgentRunControllerTest.testStopAllOk` (200, `$.stopped`); `AgentControllerTest.testDispatcherStatusOk` (`$.enabled`, `$.interval`, `$.lastTickAt`).
- [x] **Step 2: Запустить** `./gradlew test --tests "*AgentRunServiceTest" --tests "*AgentRunControllerTest" --tests "*AgentControllerTest"` — FAIL.
- [x] **Step 3: Реализовать** сервис, DTO, эндпоинты с `@Operation(summary=…)` на русском; `stopAll` — через `stop(id)` с `onErrorResume` на каждый запуск.
- [x] **Step 4: Запустить** те же тесты — PASS.
- [x] **Step 5: Commit** `Add stop-all and dispatcher status endpoints`.

---

### Task 7: Frontend — «Остановить всех» и индикатор автозапуска

**Files:**
- Modify: `frontend/src/api/types.ts`, `api/client.ts`, `hooks.ts`, `components/AgentRunsPage.tsx`, `styles.css`
- Test: `frontend/src/api/client.test.ts`, `hooks.test.tsx`, `components/AgentRunsPage.test.tsx`

**Interfaces:**
- Produces: тип `DispatcherStatus { enabled: boolean; interval: string; lastTickAt: string | null }`; `api.getDispatcherStatus()`, `api.stopAllAgentRuns(): Promise<{ stopped: number }>`; хуки `useDispatcherStatus()` (опрос раз в 30 с, как у списка запусков) и `useStopAllAgentRuns()` (инвалидирует запросы запусков — по образцу `useStopAgentRun`).

- [x] **Step 1: Тесты:** клиент вызывает `GET /api/v1/agent/dispatcher` и `POST /api/v1/agent/run/stop-all`; на странице запусков при `enabled=true` виден индикатор «Автозапуск включён», при `false` — нет; кнопка «Остановить всех» видна, только если есть активные запуски, открывает диалог подтверждения (как у `StopCross`, используйте тот же компонент подтверждения), после подтверждения вызывается `stopAllAgentRuns`.
- [x] **Step 2: Запустить** `cd frontend && npm test` — FAIL.
- [x] **Step 3: Реализовать** типы, клиент, хуки, крестик в заголовке и индикатор на `AgentRunsPage`.
- [x] **Step 4: Запустить** `cd frontend && npm test && npm run build` — PASS.
- [x] **Step 5: Commit** `Add stop-all button and dispatcher indicator`.

---

### Task 8: Документация

**Files:**
- Modify: `README.md` (раздел про агентов/`WORKFLOW.md`: ключ `active-statuses`, `app.agent.dispatcher.*`, правило «изменена после последнего запуска», ShedLock и таблица `shedlock`, эндпоинты, аварийная остановка)
- Modify: `docs/agent-guide.md` (если описывает запуск агентов: агент должен менять задачу, чтобы не быть перезапущенным только после правки человеком/ответа)
- Modify: `docs/specification/ai-task-tracker-spec.md` (REST и описание диспетчера)
- Modify: `docs/symphony-roadmap.md` (таблица и этап 3 — «сделано», ссылка на дизайн)

- [x] **Step 1: Обновить** четыре файла, строки о лимите «проверка мягкая» привести в соответствие с ShedLock.
- [x] **Step 2: Запустить** `./gradlew test` и `cd frontend && npm test` — PASS (итоговая проверка всей ветки).
- [x] **Step 3: Commit** `Document agent dispatcher`.

---

## Самопроверка

- Покрытие дизайна: флаг/интервал — Task 3; статусы — Task 2; порядок и правило A — Task 4; лимит/слоты/гонка/ShedLock — Task 1, 5; stop-all и статус — Task 6; UI — Task 7; документы — Task 8.
- Типы согласованы: `TaskLastRun`→`Map<UUID, Instant>` (Task 3) → `listDispatchCandidates` (Task 4) → `AgentDispatcher` (Task 5) → `Status` (Task 6).
- Риск, вынесенный исполнителю: при `fixedDelay` и `lockAtLeastFor` на нескольких экземплярах тик может приходиться на другой экземпляр; допустимо, главное — не более одного тика за интервал.
