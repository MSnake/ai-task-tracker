# Retry, reconcile, продолжение работы — план реализации

> **Для агентов-исполнителей:** ОБЯЗАТЕЛЬНЫЙ SUB-SKILL: используйте superpowers:subagent-driven-development (рекомендуется) или superpowers:executing-plans. Шаги — чекбоксы (`- [ ]`).

**Цель:** диспетчер повторяет сбойные запуски с экспоненциальной паузой и лимитом попыток и останавливает активные запуски у задач в `DONE` или с меткой Manual.

**Архитектура:** состояние повтора выводится из истории `agent_run` (колонка `attempt`, последний запуск задачи): кандидат на повтор — задача, чей последний запуск `FAILED`, попыток меньше лимита, пауза прошла, задача после сбоя не менялась. Изменённая задача — обычный кандидат с `attempt = 1` (правило A). Reconcile — первый шаг тика диспетчера через `AgentRunService`. Политика — ключ `retry` в `WORKFLOW.md` с умолчаниями из `app.agent.retry`.

**Стек:** Spring Boot 3.5 WebFlux + R2DBC, Liquibase, MapStruct, React + TypeScript + Vitest.

**Дизайн:** `docs/superpowers/specs/2026-11-30-retry-reconcile-design.md`; макет UI — `docs/specification/uix/agent-runs.html`.

## Глобальные ограничения

- Повторяется только `FAILED`; `STOPPED` и `SUCCESS` — никогда.
- `retry` в `WORKFLOW.md`: `max-attempts` (по умолчанию `3`, всего попыток с первой; `1` — повтор выключен), `backoff` (`PT1M`), `max-backoff` (`PT10M`). Умолчания — `app.agent.retry.max-attempts|backoff|max-backoff` в `application.yml`.
- Пауза после попытки n: `min(backoff * 2^(n-1), max-backoff)`.
- Валидация `retry`: `max-attempts >= 1` (целое), длительности положительные, `max-backoff >= backoff`, неизвестный ключ внутри `retry` — ошибка файла (`WorkflowException`).
- Любое изменение задачи после сбоя (`task.last_modify_time > finished_at`) — запуск с `attempt = 1`. Ручной и пакетный запуск пишут `attempt = 1`.
- Reconcile останавливает только запуски с `task_id`, у задачи которых статус `DONE` или `manual = true`, пропуская запуски с `stop_requested`; статус вне `active-statuses` — не причина. Работает только при `app.agent.dispatcher.enabled`.
- Причина остановки reconcile в `agent_run.error` (русский текст): `задача переведена в DONE` / `у задачи появилась метка Manual`.
- Колонка `attempt` — в существующий `changelog-1.4-create_table-agent_run.xml` (`integer`, not null, default 1, `remarks`) по прямому указанию заказчика; отдельного changeSet нет.
- Поведение `runBatch`, кнопок и `AgentRunWatchdog` не меняется. Новых зависимостей нет.
- Код и тесты по `AGENTS.md`: без `block()`, DI через конструктор, логи на русском, `message` исключений на английском, тесты с `@DisplayName`, `@Nested`, `StepVerifier`. Сначала тест, увидеть падение.
- Ветка `feature/retry-reconcile`; коммиты `Add …` / `Fix …`.

## Review Focus

- Задачу изменили после сбоя — `attempt = 1`, а не продолжение счётчика (Task 3).
- Сбой на последней попытке (`attempt == max-attempts`) — повтора нет, задача ждёт изменения (Task 3).
- Пауза не прошла (`finished_at + delay > now`) — не кандидат (Task 3).
- Последний запуск `STOPPED`/`SUCCESS` без изменений задачи — не кандидат (Task 3).
- Задача в `CHECKING`/`REVISION`/`DONE` или Manual после сбоя — повтора нет (Task 3).
- `max-attempts: 1` — повтор выключен, поведение этапа 3 (Task 3).
- Reconcile не останавливает запуск задачи в `CHECKING` и запуск с уже запрошенной остановкой (Task 4).
- Сбой остановки одного запуска не мешает остальным и запуску новых агентов (Task 4).
- Запуск без `task_id` (старый «по всем задачам») и запуск удалённой задачи reconcile не трогает (Task 4).
- Невалидный `retry` (`max-attempts: 0`, `max-backoff < backoff`, неизвестный ключ) — `WorkflowException` (Task 2).
- Невалидный `WORKFLOW.md` без рабочей версии при `maxAttempts` в списке запусков — берётся значение из `app.agent.retry` (Task 5).

---

### Task 1: `attempt` в `agent_run`, расширенная проекция последнего запуска

**Files:**
- Modify: `src/main/resources/db/changelog/init/changelog-1.4-create_table-agent_run.xml`
- Modify: `src/main/java/com/tgu/tasktracker/dao/model/entity/AgentRunEntity.java`
- Modify: `src/main/java/com/tgu/tasktracker/dao/model/projection/TaskLastRun.java`
- Modify: `src/main/java/com/tgu/tasktracker/dao/repository/AgentRunR2dbcRepository.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/entity/AgentRunEntityService.java`
- Modify: `src/main/java/com/tgu/tasktracker/model/response/AgentRunResponseDto.java`
- Test: `src/test/java/com/tgu/tasktracker/service/entity/AgentRunEntityServiceTest.java`, `src/test/java/com/tgu/tasktracker/TaskTrackerIntegrationTest.java`, `src/test/java/com/tgu/tasktracker/TestHelper.java`

**Interfaces:**
- Produces: `AgentRunEntity.attempt` (`Integer`, `@Builder.Default = 1`, `@Column("attempt")`, Javadoc «Поле БД - attempt»).
- Produces: `TaskLastRun(UUID taskId, Long finishedAt, String status, Integer attempt)` — последний завершённый запуск каждой задачи.
- Produces: `record LastRun(Instant finishedAt, AgentRunStatus status, int attempt)` (вложенный в `AgentRunEntityService`) и `Mono<Map<UUID, LastRun>> AgentRunEntityService.lastRunByTask()` — добавляется рядом с `lastFinishedByTask()`, который остаётся до Task 3 (там удаляется вместе с тестами и вызовом в `AgentDispatcher`).
- Produces: `AgentRunResponseDto.attempt` (`Integer`, `@Schema`, example `2`) и `maxAttempts` (`Integer`, `@Schema`: «Лимит попыток из политики; заполняется в списке запусков», READ_ONLY).

- [ ] **Step 1: Тесты.** В `AgentRunEntityServiceTest` добавить `testLastRunByTask`: репозиторий возвращает `new TaskLastRun(TASK_ID, 1_700_000_000_000L, "FAILED", 2)` → результат `{TASK_ID → LastRun(Instant.ofEpochMilli(1_700_000_000_000L), FAILED, 2)}`; пустой поток → пустая карта. В `TaskTrackerIntegrationTest` (строка ~126, проверка `findLastFinishedByTask`) добавить `testLastRunTakesLatestRun`: два завершённых запуска одной задачи (FAILED attempt 1 раньше, SUCCESS attempt 2 позже) → запрос вернул одну запись со `status = SUCCESS`, `attempt = 2`. В `TestHelper.createTestRun` — `attempt(1)`.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentRunEntityServiceTest" --tests "*TaskTrackerIntegrationTest"` — FAIL (компиляция). Без Docker интеграционный тест пропускается: отметить в отчёте.
- [ ] **Step 3: Реализовать.** Колонка `attempt` в changeSet 1.4 (после `error`; `remarks="Номер попытки подряд для задачи (1 - первая)"`; rollback таблицы уже есть). Entity-поле. В репозитории новый метод `findLastRunByTask` (старый `findLastFinishedByTask` остаётся): `select distinct on (task_id) task_id, finished_at, status, attempt from agent_run where task_id is not null and active = false and finished_at is not null order by task_id, finished_at desc`. `lastRunByTask()` собирает карту (`collectMap`), статус — `AgentRunStatus.valueOf`. Поля в DTO.
- [ ] **Step 4: Запустить** те же тесты и `./gradlew test` — PASS.
- [ ] **Step 5: Commit** `Add attempt column and last run projection`.

---

### Task 2: Политика `retry` в `WORKFLOW.md`

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/config/properties/AppProperties.java`
- Create: `src/main/java/com/tgu/tasktracker/service/workflow/RetryPolicy.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/workflow/WorkflowConfig.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/workflow/WorkflowParser.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/workflow/WorkflowService.java` (`defaults()`)
- Modify: `src/main/resources/application.yml`, `WORKFLOW.md`
- Test: `src/test/java/com/tgu/tasktracker/service/workflow/RetryPolicyTest.java`, `WorkflowParserTest.java`, `WorkflowServiceTest.java` (если есть)

**Interfaces:**
- Produces: `AppProperties.Agent.retry` (`AppProperties.Retry`: `int maxAttempts = 3`, `Duration backoff = PT1M`, `Duration maxBackoff = PT10M`).
- Produces: `record RetryPolicy(int maxAttempts, Duration backoff, Duration maxBackoff)` с методом `Duration delayAfter(int attempt)` = `min(backoff * 2^(attempt-1), maxBackoff)` (без переполнения при больших `attempt`).
- Produces: `WorkflowConfig` получает последний-перед-`promptTemplate` компонент `RetryPolicy retry`.

- [ ] **Step 1: Тесты.** `RetryPolicyTest` (`@Nested`): `delayAfter` при `backoff=PT1M`, `max=PT10M`: 1→`PT1M`, 2→`PT2M`, 3→`PT4M`, 5→`PT10M`, 100→`PT10M`. `WorkflowParserTest`: файл с `retry: {max-attempts: 5, backoff: PT30S, max-backoff: PT5M}` → `config.retry()` равен `new RetryPolicy(5, 30s, 5m)`; без `retry` → умолчания; ошибки `WorkflowException`: `max-attempts: 0`, `max-attempts: "x"`, `backoff: -1s`, `max-backoff: PT10S` при `backoff: PT1M`, неизвестный ключ `retry.foo`, `retry: 5` (не mapping). Существующий конструктор `WorkflowConfig` в тестах обновить.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*RetryPolicyTest" --tests "*WorkflowParserTest"` — FAIL.
- [ ] **Step 3: Реализовать** по контракту выше; в парсере ключ `retry` добавить в `ROOT_KEYS`, разбор — метод `retry(Map, RetryPolicy)` по образцу `hooks`; частично заданный `retry` дополняется умолчаниями; `max-backoff >= backoff` проверять после слияния. Дефолт в `WorkflowService.defaults()` из `agent.getRetry()`. В `application.yml` блок `retry` рядом с `dispatcher` (комментарий на русском), в `WORKFLOW.md` — закомментированный пример ключа `retry` с пояснением (комментарии YAML — не мёртвый код).
- [ ] **Step 4: Запустить** те же тесты и `./gradlew test --tests "*Workflow*"` — PASS.
- [ ] **Step 5: Commit** `Add retry policy to WORKFLOW.md`.

---

### Task 3: Кандидаты на повтор и передача `attempt` в запуск

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/service/TaskBoardService.java` (`listDispatchCandidates`, ~159–171)
- Create: `src/main/java/com/tgu/tasktracker/service/DispatchCandidate.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentLaunchService.java` (`runForTask`, `launchForTask`, `prepare`)
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentDispatcher.java` (`dispatch`, `launch`)
- Test: `TaskBoardServiceTest.java`, `AgentLaunchServiceTest.java`, `AgentDispatcherTest.java`

**Interfaces:**
- Consumes: `AgentRunEntityService.lastRunByTask()`, `LastRun` (Task 1); `WorkflowConfig.retry()`, `RetryPolicy.delayAfter` (Task 2).
- Produces: `record DispatchCandidate(TaskEntity task, int attempt)`.
- Produces: `Flux<DispatchCandidate> TaskBoardService.listDispatchCandidates(Set<TaskStatus> statuses, Map<UUID, LastRun> lastRuns, RetryPolicy retry, Instant now)`; порядок прежний (`due_date`, затем `create_time`).
- Produces: `Mono<AgentRunEntity> AgentLaunchService.runForTask(UUID taskId, int attempt)`; `runForTask(UUID)` остаётся и делегирует с `attempt = 1`; `prepare` пишет `attempt` в запуск.

- [ ] **Step 1: Тесты `TaskBoardServiceTest` (`@Nested` «Кандидаты диспетчера»)** с `retry = new RetryPolicy(3, PT1M, PT10M)`, `now` фиксирован, задача в `BACKLOG`, не Manual:
  - `testRetryAfterBackoff`: last run `FAILED`, `attempt=1`, `finishedAt = now-2m`, задача не менялась после → кандидат с `attempt = 2`.
  - `testNoRetryBeforeBackoff`: `finishedAt = now-30s`, `attempt=1` → пусто.
  - `testNoRetryWhenLimitReached`: `FAILED`, `attempt=3`, `finishedAt = now-1h` → пусто.
  - `testChangedTaskResetsAttempt`: `FAILED`, `attempt=3`, `lastModifyTime` позже `finishedAt` → кандидат с `attempt = 1`.
  - `testNoRetryAfterStoppedOrSuccess`: `STOPPED` и `SUCCESS` без изменений задачи → пусто.
  - `testNoRetryForNonActiveOrManual`: `CHECKING`, `REVISION`, `DONE`, Manual после `FAILED` → пусто.
  - `testMaxAttemptsOneDisablesRetry`: `RetryPolicy(1, …)`, `FAILED attempt=1` → пусто.
  - `testNoRunsGivesAttemptOne`: нет записи в карте → `attempt = 1`.
  - существующие проверки порядка и `lastModifyTime == null` перенести на новую сигнатуру.
- [ ] **Step 2: Тесты `AgentLaunchServiceTest`:** `testRunForTaskWithAttempt` — `runForTask(id, 2)` регистрирует запуск с `attempt == 2` (`ArgumentCaptor` на `runService.register`); `runForTask(id)` и `runBatch` — `attempt == 1`.
- [ ] **Step 3: Тесты `AgentDispatcherTest`:** `testLaunchesRetryWithAttempt` — кандидат `DispatchCandidate(task, 2)` → `launchService.runForTask(task.getId(), 2)`; свободные слоты и `busy` работают как раньше; остальные существующие тесты перевести на `lastRunByTask`/`DispatchCandidate`.
- [ ] **Step 4: Запустить** `./gradlew test --tests "*TaskBoardServiceTest" --tests "*AgentLaunchServiceTest" --tests "*AgentDispatcherTest"` — FAIL.
- [ ] **Step 5: Реализовать.** Удалить `lastFinishedByTask()` и его тесты. В `listDispatchCandidates` для каждой подходящей по статусу/Manual задачи вычислить `attempt`: нет `LastRun` или задача изменена после `finishedAt` → 1; иначе `FAILED && attempt < retry.maxAttempts() && !finishedAt.plus(retry.delayAfter(attempt)).isAfter(now)` → `attempt + 1`; иначе исключить. `AgentDispatcher.dispatch` берёт `runService.lastRunByTask()` и `workflow.retry()`, `Instant.now()`; в `launch` вызывает `runForTask(c.task().getId(), c.attempt())`; в логе тика при `attempt > 1` — info «Диспетчер: повтор запуска, задача {}, попытка {} из {}».
- [ ] **Step 6: Запустить** те же тесты и `./gradlew test` — PASS.
- [ ] **Step 7: Commit** `Add retry of failed agent runs to dispatcher`.

---

### Task 4: Reconcile запусков

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentRunService.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentDispatcher.java`
- Test: `AgentRunServiceTest.java`, `AgentDispatcherTest.java`

**Interfaces:**
- Consumes: `AgentRunEntityService.findActive()`, `finishIfActive`, `requestStop`; `TaskEntityService.findAllLight(null)` (как в `titles()`).
- Produces: `Mono<Integer> AgentRunService.reconcile()` — число остановленных запусков; причина в `error` (см. «Глобальные ограничения»). Внутренний `doStop(run, reason)`: для локального процесса и «сироты» — `finishIfActive(id, STOPPED, null, reason)`; для чужого экземпляра — `requestStop` (причина не пишется: ограничение, записать в Javadoc).
- Produces: `AgentDispatcher` получает зависимость `AgentRunService` и вызывает `reconcile()` перед выбором кандидатов.

- [ ] **Step 1: Тесты `AgentRunServiceTest` (`@Nested` «Reconcile»):** `testStopsRunOfDoneTask` (локальный процесс: `finishIfActive(id, STOPPED, null, "задача переведена в DONE")`, `registry.destroy`), `testStopsRunOfManualTask` (причина про метку Manual), `testKeepsRunOfCheckingTask` (`CHECKING` — не останавливается), `testSkipsRunWithStopRequested`, `testIgnoresRunWithoutTaskOrWithMissingTask`, `testRemoteRunGetsStopRequest` (чужой `instanceId` → `requestStop`), `testFailureOfOneRunDoesNotStopOthers` (первый `doStop` падает → второй остановлен, результат 1). Ожидаемые значения — число остановленных.
- [ ] **Step 2: Тесты `AgentDispatcherTest`:** `testReconcileRunsBeforeLaunch` (`InOrder`: `reconcile()` раньше `listDispatchCandidates`); `testReconcileFailureDoesNotBlockLaunch` (`reconcile()` → `Mono.error` → запуск новых всё равно происходит, `warn` в лог); `testDisabledSkipsReconcile` (`enabled=false` — `verifyNoInteractions` у `AgentRunService`); `testInvalidWorkflowSkipsTick` (нет рабочего `WORKFLOW.md` — тик пропущен целиком, `reconcile()` не вызывается).
- [ ] **Step 3: Запустить** `./gradlew test --tests "*AgentRunServiceTest" --tests "*AgentDispatcherTest"` — FAIL.
- [ ] **Step 4: Реализовать** `reconcile()`: `Mono.zip(titles(), findActive().collectList())` → для запусков с `taskId`, найденной задачей, `!stopRequested` и (`status == DONE` или `Boolean.TRUE.equals(manual)`) — `concatMap` по `doStop(run, reason)` с `onErrorResume` (log.error, 0); `doOnSuccess` — info с числом. `titles()` уже возвращает `TaskEntity` — переиспользовать. В `AgentDispatcher.dispatch()` после проверки `workflow` — `agentRunService.reconcile().onErrorResume(e -> { log.warn(...); return Mono.just(0); }).then(<прежняя цепочка>)`; конструктор и `AgentDispatcherTest.setUp` обновить.
- [ ] **Step 5: Запустить** те же тесты и `./gradlew test` — PASS.
- [ ] **Step 6: Commit** `Add reconcile of agent runs to dispatcher`.

---

### Task 5: `maxAttempts` в ответе API

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentRunView.java`
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentRunService.java`
- Modify: `src/main/java/com/tgu/tasktracker/mapper/function/AgentRunResultMapper.java`
- Test: `AgentRunServiceTest.java`, `AgentRunControllerTest.java`

**Interfaces:**
- Consumes: `WorkflowService.current().retry().maxAttempts()` (Task 2); `AppProperties.Agent.retry` как запасной вариант.
- Produces: `record AgentRunView(AgentRunEntity run, String taskTitle, String taskKey, int maxAttempts)`; `AgentRunResultMapper.viewToResponseDto` пишет `dto.maxAttempts`; `AgentRunService` получает зависимость `WorkflowService`, приватный `int maxAttempts()` — из `workflowService.current()`, при `ImpossibleOperationException` (нет рабочей версии файла) — из `properties.getAgent().getRetry().getMaxAttempts()`.

- [ ] **Step 1: Тесты.** `AgentRunServiceTest`: `testListContainsMaxAttempts` (файл с `retry.max-attempts: 5` → `view.maxAttempts() == 5`), `testMaxAttemptsFallsBackToProperties` (`WorkflowService.current()` бросает `ImpossibleOperationException` → значение из `AppProperties`). `AgentRunControllerTest`: `GET /api/v1/agent/run` → JSON содержит `attempt` и `maxAttempts` (`jsonPath("$[0].attempt").isEqualTo(2)`, `$[0].maxAttempts` `3`).
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentRunServiceTest" --tests "*AgentRunControllerTest"` — FAIL.
- [ ] **Step 3: Реализовать** по контракту; `view(...)` принимает `maxAttempts`; конструкторы в тестах обновить.
- [ ] **Step 4: Запустить** `./gradlew test` — PASS целиком.
- [ ] **Step 5: Commit** `Add maxAttempts to agent run response`.

---

### Task 6: Интерфейс — попытки на странице запусков

**Files:**
- Modify: `frontend/src/api/types.ts` (`AgentRun`: `attempt?: number`, `maxAttempts?: number`)
- Modify: `frontend/src/utils/format.ts`
- Modify: `frontend/src/components/AgentRunsPage.tsx`, `frontend/src/components/AgentRunLog.tsx`
- Test: `frontend/src/utils/format.test.ts`, `AgentRunsPage.test.tsx`, `AgentRunLog.test.tsx`

**Interfaces:**
- Produces: `attemptLabel(run: AgentRun): string | null` — `«попытка N из M»`, если `attempt > 1` (без `maxAttempts` — `«попытка N»`), иначе `null`.
- Produces: `limitExhausted(run: AgentRun): boolean` — `status === 'FAILED' && attempt >= maxAttempts && maxAttempts > 0`.

- [ ] **Step 1: Тесты.** `format.test.ts`: `attemptLabel` — `{attempt:1,maxAttempts:3}` → `null`; `{attempt:2,maxAttempts:3}` → `'попытка 2 из 3'`; `{attempt:2}` → `'попытка 2'`; `{}` → `null`. `limitExhausted`: FAILED 3/3 → `true`; FAILED 2/3 → `false`; STOPPED 3/3 → `false`. `AgentRunsPage.test.tsx`: запуск `RUNNING` с `attempt:2,maxAttempts:3` показывает «попытка 2 из 3»; `FAILED 3/3` — «код 1 · попытка 3 из 3» и «лимит исчерпан: ждёт изменения задачи»; запуск с `attempt:1` строки не содержит. `AgentRunLog.test.tsx`: при `attempt > 1` в шапке «Попытка: 2 из 3», иначе не показывается.
- [ ] **Step 2: Запустить** `cd frontend && npm test -- format AgentRunsPage AgentRunLog` — FAIL.
- [ ] **Step 3: Реализовать** по макету `docs/specification/uix/agent-runs.html`: строка `muted` под `AgentRunStatusBadge` (у активного — отдельной строкой; у завершённого — в одной строке с «код N» через « · »), у `limitExhausted` — вторая `muted`-строка; в шапке лога — пункт «Попытка: N из M» перед `active`. Новых цветов и кнопок нет.
- [ ] **Step 4: Запустить** `cd frontend && npm test` и `npm run build` — PASS.
- [ ] **Step 5: Commit** `Show retry attempts on agent runs page`.

---

### Task 7: Продолжение после ответа, итоговая проверка

**Files:**
- Test: `src/test/java/com/tgu/tasktracker/service/TaskBoardServiceTest.java`

- [ ] **Step 1: Тест `testAnswerReturnsTaskToCandidates`** в `TaskBoardServiceTest`: задача `REVISION` с запуском `SUCCESS` → не кандидат; после ответа на вопрос она переведена в `IN_PROGRESS` с `lastModifyTime` позже `finishedAt` → кандидат с `attempt = 1`. Запустить — PASS (поведение уже есть; тест фиксирует его). Если FAIL — это баг этапа 3: остановиться и разобрать через systematic-debugging.
- [ ] **Step 2: Commit** `Add test for task returning to dispatcher after answer`.

---

### Task 8: Обновление всей документации проекта

Документация проекта — всё в `docs/specification/` (`ai-task-tracker-spec.md`, `uix/agent-runs.html`, `uix/workspaces.html`) плюс `README.md`, `docs/agent-guide.md`, `docs/symphony-roadmap.md`, `WORKFLOW.md`. Правки вносятся после Task 1–7 по фактическому коду (имена, значения, тексты сверять с ним, не с планом).

**Files:**
- Modify: `docs/specification/ai-task-tracker-spec.md`
- Modify: `docs/specification/uix/agent-runs.html` (сверка с реализованным UI)
- Check (правок не ожидается): `docs/specification/uix/workspaces.html`
- Modify: `README.md` (раздел «Автозапуск агентов: диспетчер», ~90–107), `docs/agent-guide.md` (~127), `docs/symphony-roadmap.md`, `WORKFLOW.md`

- [ ] **Step 1: Спецификация, требования** (`ai-task-tracker-spec.md`):
  - **п. 32** (`agent_run`): добавить колонку `attempt` (`integer`, not null, default 1; номер попытки подряд; ручной и пакетный запуск — 1) в перечень полей; проверить, что список колонок совпадает с `changelog-1.4`.
  - **п. 34** (остановка и наблюдатель): добавить остановку reconcile (`STOPPED`, причина в `error`: «задача переведена в DONE» / «у задачи появилась метка Manual»; для запуска чужого экземпляра причина не пишется); в «API чтения» — `attempt` и `maxAttempts` в ответе `GET /api/v1/agent/run` и `/{id}`.
  - **п. 35** (страница запусков): строка «попытка N из M» (только при `attempt > 1`), «лимит исчерпан: ждёт изменения задачи» у FAILED на последней попытке, «Попытка: N из M» в шапке лога; ссылка на макет.
  - **п. 43** (`WORKFLOW.md`): ключ `retry` (`max-attempts`, `backoff`, `max-backoff`, умолчания `3` / `PT1M` / `PT10M`, умолчания из `app.agent.retry`, правила валидации), в перечень «неизвестный ключ — ошибка» ничего не менять.
  - **п. 44** (диспетчер): заменить «сбойный/остановленный запуск сам не повторяется — этап 4 роадмапа» правилами этапа 4 — повтор только `FAILED`, формула паузы `min(backoff * 2^(n-1), max-backoff)`, сброс счётчика при изменении задачи, `STOPPED` не повторяется, reconcile в начале каждого тика (только `DONE` и Manual), продолжение после ответа человека; ссылка на `docs/superpowers/specs/2026-11-30-retry-reconcile-design.md`.
  - **Scope / Вне scope** (строки ~12–31): если там сказано, что повторы или reconcile не делаются, — исправить.
- [ ] **Step 2: Спецификация, критерии приёмки** — новые Given/When/Then рядом с критериями диспетчера и `WORKFLOW.md` (~168–177): повтор через паузу с `attempt = 2`; нет повтора после лимита; нет повтора при `STOPPED`; задача изменена после сбоя → `attempt = 1`; задача `DONE`/Manual при активном запуске → `STOPPED` с причиной; `CHECKING` не останавливается; ответ на вопрос возвращает задачу в кандидаты; `WORKFLOW.md` с некорректным `retry` отклоняется с прежней рабочей версией; строки «попытка N из M» в UI.
- [ ] **Step 3: Спецификация, дизайн / технические детали / риски / тесты:**
  - «Дизайн» (~180–194): в пункте «Макет страницы «Запуски агентов»» упомянуть строки попыток и причину остановки reconcile.
  - «Технические детали» (~209–214): в пунктах «Запуски агентов», «`WORKFLOW.md`», «Frontend запусков» и «Миграции» добавить `attempt`, `RetryPolicy`, `DispatchCandidate`, `AgentRunService.reconcile`, `LastRun`/`lastRunByTask`, `attemptLabel`/`limitExhausted`; в «Миграциях» — `attempt` в `changelog-1.4` (схема остаётся в итоговом виде, отдельного `add_column` нет).
  - «Зависимости и риски»: повторы тратят токены (лимит `max-attempts`, задержка, выключенный по умолчанию диспетчер, `stop-all`); причина остановки reconcile не пишется для запусков чужих экземпляров; на уже развёрнутых БД правка `changelog-1.4` требует пересоздания схемы или сброса checksum.
  - «Тестирование»: добавить строки про `RetryPolicy`, парсер `retry`, кандидатов на повтор, `reconcile`, `maxAttempts` в контроллере, Vitest для `attemptLabel`/`limitExhausted`/`AgentRunsPage`/`AgentRunLog`.
- [ ] **Step 4: Макеты `uix/`.** Сверить `agent-runs.html` с реализованным UI (тексты, порядок строк, стили `muted`); расхождения — править макет, а не код, если не баг. Открыть `workspaces.html`, убедиться, что страница не затронута (правок нет — отметить в отчёте).
- [ ] **Step 5: Остальная документация.** `README.md`: ключ `retry`, формула паузы, `STOPPED` не повторяется, reconcile и его причины, ограничение для чужих экземпляров, `attempt`/`maxAttempts` в `GET /api/v1/agent/run`. `docs/agent-guide.md`: агент может быть перезапущен после сбоя и остановлен при переводе задачи в `DONE`/Manual — вести работу идемпотентно. `docs/symphony-roadmap.md`: строка «Retry с backoff и reconcile» — «**Сделано**», этап 4 — «сделано» со ссылкой на дизайн, обновить блок «Где мы сейчас» и порядок. `WORKFLOW.md`: пример `retry` (если не добавлен в Task 2).
- [ ] **Step 6: Проверка документации:** `grep -rn "этап 4|не повторяется" README.md docs/ WORKFLOW.md` — не осталось устаревших утверждений; все ссылки на файлы существуют (`ls` по путям из правок); имена и значения в документах совпадают с кодом (`grep` по `max-attempts`, `max-backoff`, `attempt`).
- [ ] **Step 7: Отметить** чекбоксы выполненных шагов в этом плане.
- [ ] **Step 8: Итоговая проверка:** `./gradlew test` и `cd frontend && npm test && npm run build` — PASS; прочитать итог (число тестов, пропущенные Testcontainers отметить в отчёте).
- [ ] **Step 9: Commit** `Document retry and reconcile`.
