# Учёт запусков агентов, остановка и страница запусков — план реализации

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Фиксировать каждый запуск агента в таблице `agent_run`, останавливать агентов, автоматически останавливать «зависших» и показывать запуски с логом на отдельной странице.

**Architecture:** Состояние запусков хранится в БД (`agent_run`), процессы (`Process`) — в памяти экземпляра-владельца (`AgentProcessRegistry`). Остановка и контроль простоя идут через БД: любой экземпляр ставит `stop_requested`, наблюдатель (`@Scheduled`) на каждом экземпляре убивает свои процессы и закрывает запуски с неменяющимся логом (лог на общем диске). Frontend переключает вид «Доска» ↔ «Запуски агентов» без роутера.

**Tech Stack:** Java 21, Spring Boot 3.5 (WebFlux, R2DBC PostgreSQL, Liquibase, `@Scheduled`), MapStruct, Lombok, JUnit 5 + Mockito + StepVerifier + WebTestClient, Testcontainers; React + TypeScript + Vite, TanStack Query, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-26-agent-runs-design.md`, требования — `docs/tasks/2026-10-21-ai-task-tracker.md` (п. 32–35, критерии приёмки), макет — `docs/specification/uix/agent-runs.html` (открыть в браузере).

## Global Constraints

- Статусы запуска ровно: `RUNNING`, `SUCCESS`, `FAILED`, `STOPPED` (не `LOST`, не `STOPED`). При старте приложения статусы запусков не меняются.
- Флаг `active`: `true` при создании запуска, `false` при любом завершении. Все переходы в конечное состояние — только условным обновлением `where active = true` (завершение процесса не перезаписывает `STOPPED`).
- Миграция — отдельный changeSet `changelog-1.4-create_table-agent_run` (`id` = имя файла, `<comment>`, `remarks` на каждой колонке, `<rollback>`); применённые changeSet'ы не править; время — `bigint` epoch ms, `default ${now}`.
- Схема `agent_run`: `id uuid`, `task_id uuid null` (FK на `task(id)` `ON DELETE CASCADE`), `agent_id varchar(32)`, `model varchar(128) null`, `pid bigint null`, `log_file varchar(512)`, `instance_id varchar(128)`, `status varchar(16)`, `active boolean`, `stop_requested boolean default false`, `exit_code integer null`, `started_at bigint`, `finished_at bigint null`, `error text null`, + 4 аудит-колонки как в `task_question`. Частичные уникальные индексы `where active`: по `task_id` (при `task_id is not null`) и один на «все задачи» (`task_id is null`).
- Не более одного активного запуска на задачу и одного «по всем» (нарушение → `ImpossibleOperationException`, 409, пользовательское сообщение «Агент уже запущен и ещё работает»).
- Остановка: `POST /api/v1/agent/run/{id}/stop`; неактивный запуск → 409 «Агент уже не работает»; неизвестный → 404 «Запуск агента не найден». Процесс по сохранённому pid никогда не убивается — только `Process` из памяти своего экземпляра (потомки `descendants().destroy()`, затем `destroy`, через `app.agent.stop-timeout` `destroyForcibly`).
- API чтения: `GET /api/v1/agent/run?taskId=&status=&active=` (новые сверху), `GET /api/v1/agent/run/{id}`, `GET /api/v1/agent/run/{id}/log?tail=` (КБ; по умолчанию `app.agent.log-tail-kb=200`, максимум 2048, иначе 422; `text/plain; charset=utf-8`). Путь лога берётся только из БД.
- Новые свойства (`app.*`): `instance-id` (в `application.yml`: `${HOSTNAME:${COMPUTERNAME:local}}:${server.port:8080}` — стабилен между рестартами), `agent.watchdog-interval` = 10 с, `agent.idle-timeout` = 30 мин, `agent.stop-timeout` = 5 с, `agent.log-tail-kb` = 200.
- Остановка «по всем» отдельно не выделяется: запуск «по всем задачам» — строка с `task_id = null`.
- Цвета UI — палитра (белый/серый/голубой/чёрный); единственное исключение — красный `#d92d20` у иконки остановки (`--danger`). Крестик остановки — SVG «от руки», без обводки и круга, наклон ≈ −4°, `aria-label` «Остановить агента».
- Код-стайл и архитектура — по `APPEND_SYSTEM.md` (слои, `@RequiredArgsConstructor`, комментарии/логи на русском, `message` исключений на английском, `userMessage` на русском, никаких `block()`/`Thread.sleep` в реактивных цепочках, файловые операции — на `Schedulers.boundedElastic()`).
- Коммиты — короткие английские `Add …` / `Fix …`; в конце каждой задачи — коммит.

## Review Focus

- Задачу удалили, пока агент работает (строка `agent_run` удалена каскадом) → наблюдатель убивает локальный процесс без строки (Task 6).
- Лог-файл ещё не создан или удалён → простой считается от `started_at`, чтение лога возвращает пустую строку, а не 404 (Tasks 5, 6).
- Процесс завершился одновременно с остановкой → итоговый статус `STOPPED`, а не `FAILED`/`SUCCESS` (Tasks 2, 4).
- Процесс не запустился после вставки строки (нет исполняемого файла) → строка `FAILED`, активная блокировка снята, клиент получает 409 (Task 4).
- Лог содержит многобайтный UTF-8/очень большой → хвост режется по границе символа и не превышает `tail` КБ; `tail` ≤ 0 или > 2048 → 422 (Task 5).

---

## File Structure

Backend (`src/main/java/com/tgu/tasktracker/`):
- Create `dao/model/type/AgentRunStatus.java`, `dao/converter/AgentRunStatusToStringConverter.java`, `dao/converter/StringToAgentRunStatusConverter.java` — enum и converters.
- Create `dao/model/entity/AgentRunEntity.java`, `dao/repository/AgentRunR2dbcRepository.java`.
- Create `service/entity/AgentRunEntityService.java` — CRUD и условные обновления.
- Create `service/AgentProcessRegistry.java` — процессы экземпляра в памяти, остановка дерева процессов.
- Modify `service/AgentLaunchService.java` — запись `agent_run`, onExit, pid; возвращает `AgentRunEntity`.
- Create `service/AgentRunService.java` (список/получение/остановка), `service/AgentLogService.java` (хвост лога), `service/AgentRunView.java` (record: `AgentRunEntity run`, `String taskTitle`).
- Create `service/AgentRunWatchdog.java`, `config/SchedulingConfig.java` (`@EnableScheduling`).
- Create `mapper/entity/AgentRunEntityMapper.java`, `mapper/function/AgentRunResultMapper.java`.
- Modify `model/response/AgentRunResponseDto.java` (расширить), `controller/AgentController.java` (маппинг entity→DTO); Create `controller/AgentRunController.java`.
- Modify `config/properties/AppProperties.java`, `config/database/DatabaseConfig.java`, `src/main/resources/application.yml`, `db/changelog/changelog-master.xml`; Create `db/changelog/init/changelog-1.4-create_table-agent_run.xml`.

Frontend (`frontend/src/`):
- Modify `api/types.ts`, `api/client.ts`, `hooks.ts`, `App.tsx`, `components/ConfirmDialog.tsx`, `styles.css`.
- Create `assets/runs-list.svg`, `components/AgentRunsPage.tsx`, `components/AgentRunLog.tsx`, `components/AgentRunStatusBadge.tsx`, `components/StopCross.tsx`, `components/AgentRunsButton.tsx` + `*.test.tsx`.

Docs: Modify `README.md`.

Тесты зеркально коду (`src/test/java/com/tgu/tasktracker/...`); общие данные — в `TestHelper`.

---

### Task 1: Схема БД, enum, entity, repository, свойства

**Files:**
- Create: `db/changelog/init/changelog-1.4-create_table-agent_run.xml`; Modify: `db/changelog/changelog-master.xml`
- Create: `AgentRunStatus`, оба converters, `AgentRunEntity`, `AgentRunR2dbcRepository`
- Modify: `DatabaseConfig` (регистрация converters), `AppProperties`, `application.yml`
- Test: `src/test/java/com/tgu/tasktracker/dao/converter/AgentRunStatusConvertersTest.java`, `TaskTrackerIntegrationTest` (новый метод)

**Interfaces:**
- Produces:
  - `enum AgentRunStatus { RUNNING, SUCCESS, FAILED, STOPPED }`
  - `AgentRunEntity extends BaseEntity` (`@Table("agent_run")`): `UUID taskId`, `String agentId`, `String model`, `Long pid`, `String logFile`, `String instanceId`, `AgentRunStatus status`, `Boolean active`, `Boolean stopRequested`, `Integer exitCode`, `Instant startedAt`, `Instant finishedAt`, `String error`.
  - `AgentRunR2dbcRepository extends R2dbcRepository<AgentRunEntity, UUID>`:
    - `Flux<AgentRunEntity> findByActiveTrue()`
    - `Flux<AgentRunEntity> search(UUID taskId, String status, Boolean active)` — `@Query`, необязательные фильтры через `cast(:p as <type>) is null or …`, сортировка `started_at desc`
    - `@Modifying Mono<Integer> finishIfActive(UUID id, String status, Integer exitCode, Long finishedAt, String error)` — `set status, active=false, exit_code, finished_at, error, last_modify_time=<now ms> where id=:id and active = true`
    - `@Modifying Mono<Integer> requestStop(UUID id)` — `stop_requested = true where id and active`
    - `@Modifying Mono<Integer> updatePid(UUID id, Long pid)`
  - `AppProperties.instanceId` (String, по умолчанию `"local"`); `AppProperties.Agent`: `Duration watchdogInterval = 10s`, `Duration idleTimeout = 30min`, `Duration stopTimeout = 5s`, `int logTailKb = 200`.

- [ ] **Step 1: Write the failing tests**
  `AgentRunStatusConvertersTest`: для каждого `AgentRunStatus` write→`name()`, read→исходный enum. В `TaskTrackerIntegrationTest` добавить `testAgentRunSchema`: создать задачу; сохранить два `AgentRunEntity` (`active=true`, `taskId` задачи) — второй `save` падает `DataIntegrityViolationException`; два запуска `taskId=null, active=true` — второй падает; после `finishIfActive(id, "SUCCESS", 0, now, null)` (результат 1) повторный вызов возвращает 0; `search(null, null, true)` возвращает только активные; `search(taskId, "SUCCESS", null)` — только завершённые этой задачи; удаление задачи каскадно удаляет её запуски.
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentRunStatusConvertersTest' --tests '*TaskTrackerIntegrationTest'` — Expected: FAIL (классы/таблица отсутствуют; интеграционный пропускается без Docker — тогда FAIL только у unit-теста).
- [ ] **Step 3: Implement** по Global Constraints: XML-миграция (индексы — через `<sql>` с `<rollback>`: `create unique index uq_agent_run_active_task on agent_run (task_id) where active and task_id is not null`, `create unique index uq_agent_run_active_all on agent_run ((true)) where active and task_id is null`; обычный индекс по `(task_id)`), enum, converters (по образцу `TaskStatus*Converter`), entity (все поля с `@Column` и Javadoc «Поле БД - …»), repository, регистрация converters в `DatabaseConfig`, свойства в `AppProperties` + `application.yml` (`app.instance-id`, `app.agent.watchdog-interval/idle-timeout/stop-timeout/log-tail-kb`). Если `null`-параметры `@Query` не биндятся в R2DBC — `search` реализовать default-методом над derived-методами, тест тот же.
- [ ] **Step 4: Run** тесты из Step 2 — Expected: PASS (интеграционный — PASS или SKIPPED без Docker).
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Add agent_run table, entity and repository"`

---

### Task 2: AgentRunEntityService и маппер

**Files:**
- Create: `service/entity/AgentRunEntityService.java`, `mapper/entity/AgentRunEntityMapper.java`
- Modify: `model/response/AgentRunResponseDto.java`
- Test: `service/entity/AgentRunEntityServiceTest.java` (`@SpringJUnitConfig`/Mockito репозитория, `StepVerifier`), `mapper/entity/AgentRunEntityMapperTest.java`

**Interfaces:**
- Consumes: `AgentRunR2dbcRepository` (Task 1).
- Produces:
  - `AgentRunEntityService extends BaseEntityService<AgentRunEntity, UUID>`:
    - `Mono<AgentRunEntity> register(AgentRunEntity run)` — `@Transactional` save; `DataIntegrityViolationException` → `ImpossibleOperationException("Agent is already running", "Агент уже запущен и ещё работает")`
    - `Mono<AgentRunEntity> getById(UUID id)` — `NotFoundException("Agent run not found: " + id, "Запуск агента не найден")`
    - `Flux<AgentRunEntity> search(UUID taskId, AgentRunStatus status, Boolean active)`
    - `Flux<AgentRunEntity> findActive()`; `Flux<AgentRunEntity> findAllByIds(Collection<UUID> ids)`
    - `Mono<Boolean> finishIfActive(UUID id, AgentRunStatus status, Integer exitCode, String error)` — `true`, если строка обновлена (`finishedAt = Instant.now()`)
    - `Mono<Boolean> requestStop(UUID id)`; `Mono<Void> updatePid(UUID id, Long pid)`
  - `AgentRunResponseDto` (+`@Schema` на каждом поле) с полями: `UUID id`, `UUID taskId`, `String taskTitle`, `String agentId`, `String model`, `Long pid`, `AgentRunStatus status`, `Boolean active`, `Boolean stopRequested`, `Integer exitCode`, `Instant startedAt`, `Instant finishedAt`, `String error`, `String logFile`, `String instanceId`. Существующие поля `taskId`, `pid`, `startedAt`, `logFile` сохраняются.
  - `AgentRunEntityMapper extends BaseEntityMapper<AgentRunEntity>`: `AgentRunResponseDto entityToResponseDto(AgentRunEntity)`; `patchEntityFromEntity` игнорирует `id`, `createTime`, `createUser`.

- [ ] **Step 1: Write the failing tests** — `register` при `DataIntegrityViolationException` из репозитория → `expectError(ImpossibleOperationException.class)`; `getById` пусто → `NotFoundException`; `finishIfActive` при репозитории `1` → `true`, при `0` → `false` и в репозиторий уходит `status.name()` и `finishedAt` в мс; `search(null, STOPPED, true)` передаёт `"STOPPED"`; маппер: все поля entity → DTO.
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentRunEntityServiceTest' --tests '*AgentRunEntityMapperTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** сервис (логи `doOnSuccess`/`doOnError` с `runId`/`taskId`), маппер, расширение DTO.
- [ ] **Step 4: Run** те же тесты — Expected: PASS.
- [ ] **Step 5: Commit:** `git commit -am "Add agent run entity service and mapper"` (после `git add -A src`).

---

### Task 3: AgentProcessRegistry

**Files:**
- Create: `service/AgentProcessRegistry.java`
- Test: `service/AgentProcessRegistryTest.java`

**Interfaces:**
- Consumes: `AppProperties.Agent.stopTimeout`.
- Produces: `@Component AgentProcessRegistry` (`@RequiredArgsConstructor`, `AppProperties properties`):
  - `void register(UUID runId, Process process)`; `Optional<Process> find(UUID runId)`; `Set<UUID> ids()` (копия); `void remove(UUID runId)`
  - `boolean destroy(UUID runId)` — блокирующий (вызывать на `boundedElastic`): `true`, если процесс был в реестре; завершает потомков (`process.descendants().forEach(ProcessHandle::destroy)`), `process.destroy()`, ждёт `stopTimeout`, при неудаче `destroyForcibly()` для потомков и процесса; удаляет из реестра.

- [ ] **Step 1: Write the failing tests** (мок `Process`/`ProcessHandle`): `destroy` неизвестного id → `false`, ничего не вызывается; известный → `descendants` уничтожены, `process.destroy()` вызван, реестр пуст; `waitFor(...)` вернул `false` → вызван `destroyForcibly()`; `ids()` возвращает снимок (изменение не влияет на реестр).
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentProcessRegistryTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** на `ConcurrentHashMap<UUID, Process>`; `InterruptedException` → восстановить флаг прерывания и `destroyForcibly()`.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Add agent process registry"`

---

### Task 4: AgentLaunchService пишет agent_run

**Files:**
- Modify: `service/AgentLaunchService.java`, `controller/AgentController.java`
- Modify tests: `service/AgentLaunchServiceTest.java`, `controller/AgentControllerTest.java`, `TestHelper.java` (добавить `RUN_ID`, `createTestRun(AgentRunStatus status, boolean active)`)

**Interfaces:**
- Consumes: `AgentRunEntityService` (Task 2), `AgentProcessRegistry` (Task 3), существующие `AppProperties`, `TaskBoardService`, `AgentProcessStarter`.
- Produces: конструктор `AgentLaunchService(AppProperties, TaskBoardService, AgentProcessStarter, AgentRunEntityService, AgentProcessRegistry)`; `Mono<AgentRunEntity> runForTask(UUID taskId)`; `Mono<AgentRunEntity> runForAll()`. `listAvailable()`/`defaultAgentId()` без изменений. Контроллер маппит entity через `AgentRunEntityMapper.entityToResponseDto`, ответ 202.

Алгоритм запуска (вместо `ConcurrentHashMap<UUID, Process> running` и `synchronized`): проверка `enabled` → профиль и команда → `logFile` (как сейчас) → `register(AgentRunEntity{taskId|null, agentId, model, logFile, instanceId=properties.getInstanceId(), status=RUNNING, active=true, stopRequested=false, startedAt=now})` → запуск процесса на `boundedElastic` → `registry.register(run.id, process)`, `updatePid` → подписка на `Mono.fromFuture(process.onExit())`: `finishIfActive(id, exit==0 ? SUCCESS : FAILED, exit, null)` затем `registry.remove(id)`. Ошибка запуска процесса → `finishIfActive(id, FAILED, null, message)` и `ImpossibleOperationException` с прежним сообщением. Дубль (индекс) → 409 уже из `register`. Возвращаемая entity содержит `pid`.

- [ ] **Step 1: Write the failing tests** (обновить существующие под новый конструктор и тип результата):
  - `testRunForTask`: в `register` ушла строка `RUNNING`/`active=true`/`taskId`/`agentId="pi"`/`instanceId`/`logFile` с префиксом `logs/agent/agent-<taskId>`; результат — entity с `pid == 4242`.
  - `testRunForAll`: `taskId == null`.
  - `testDuplicate`: `register` → `ImpossibleOperationException` → результат ошибка, `starter.start` не вызывался.
  - `testStartFailure`: `starter.start` бросает `IOException` → `finishIfActive(id, FAILED, null, anyString())` и `ImpossibleOperationException`.
  - `testExitZero`/`testExitNonZero`: завершённый `CompletableFuture<Process>` из `process.onExit()` с `exitValue` 0/3 → `finishIfActive(id, SUCCESS, 0, null)` / `(id, FAILED, 3, null)`, `registry.remove(id)`.
  - Обновить `AgentControllerTest`: `launchService.runForTask` отдаёт entity; тело ответа содержит `id`, `status`, `active`.
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentLaunchServiceTest' --tests '*AgentControllerTest'` — Expected: FAIL (компиляция/поведение).
- [ ] **Step 3: Implement** по алгоритму; Manual-проверка (`boardService.getTaskForAgent`) и подстановка модели сохраняются без изменений; логи `doOnSuccess` info с `runId`, `taskId`, `pid`.
- [ ] **Step 4: Run** — Expected: PASS; затем `./gradlew test` целиком — Expected: PASS (интеграционный тест может быть SKIPPED).
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Record agent runs in database on launch"`

---

### Task 5: AgentRunService (список, остановка) и AgentLogService

**Files:**
- Create: `service/AgentRunService.java`, `service/AgentRunView.java`, `service/AgentLogService.java`
- Test: `service/AgentRunServiceTest.java`, `service/AgentLogServiceTest.java` (`@TempDir`)

**Interfaces:**
- Consumes: `AgentRunEntityService`, `AgentProcessRegistry`, `TaskEntityService` (`Flux<TaskEntity> findAll()`), `AppProperties`.
- Produces:
  - `record AgentRunView(AgentRunEntity run, String taskTitle)`
  - `AgentRunService`: `Flux<AgentRunView> list(UUID taskId, AgentRunStatus status, Boolean active)`; `Mono<AgentRunView> get(UUID id)`; `Mono<AgentRunView> stop(UUID id)`
  - `AgentLogService`: `Mono<String> readTail(UUID runId, Integer tailKb)` — `tailKb == null` → `logTailKb`; `≤ 0` или `> 2048` → `ValidationException("Invalid tail: …", "Размер хвоста лога должен быть от 1 до 2048 КБ")`

Логика `stop(id)`: `getById`; `active == false` → `ImpossibleOperationException("Agent run is not active: …", "Агент уже не работает")`; если `registry.find(id)` есть → `finishIfActive(id, STOPPED, null, null)` затем `registry.destroy(id)` на `boundedElastic`; иначе если `run.instanceId` равен `properties.getInstanceId()` (процесса нет после перезапуска) → `finishIfActive(id, STOPPED, null, "Процесс агента недоступен после перезапуска сервера")`; иначе (чужой экземпляр) → `requestStop(id)`. Результат — актуальная строка из БД. `list` подставляет `taskTitle` одним запросом всех задач (`Map<UUID,String>`), для `taskId == null` заголовок пуст.
`readTail`: файл на общем диске по `run.logFile`; нет файла → `""`; читает последние N КБ через `RandomAccessFile` на `boundedElastic`, отбрасывает неполные UTF-8 байты в начале, декодирует UTF-8.

- [ ] **Step 1: Write the failing tests:**
  - `testStopLocal`: процесс в реестре → `finishIfActive(.., STOPPED, null, null)` и `registry.destroy(id)` вызваны (порядок: сначала БД).
  - `testStopOrphanOwnInstance`: нет процесса, `instanceId` совпал → `finishIfActive` STOPPED с сообщением, `destroy` не вызван.
  - `testStopForeignInstance`: `instanceId` другой → `requestStop(id)`, `finishIfActive`/`destroy` не вызваны.
  - `testStopInactive` → `ImpossibleOperationException`; `testStopUnknown` → `NotFoundException`.
  - `testListFillsTaskTitle`.
  - `readTail`: файл 1 КБ при `tailKb=1` → весь текст; файл 3 КБ → ровно хвост ≤ 1024 байт и без «мусорного» символа U+FFFD в начале (текст с кириллицей); файл отсутствует → `""`; `tailKb=0` и `2049` → `ValidationException`.
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentRunServiceTest' --tests '*AgentLogServiceTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** по описанию, логи `doOnSuccess` info (`runId`, `status`).
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Add agent run service with stop and log tail"`

---

### Task 6: AgentRunWatchdog

**Files:**
- Create: `service/AgentRunWatchdog.java`, `config/SchedulingConfig.java` (`@Configuration @EnableScheduling`)
- Test: `service/AgentRunWatchdogTest.java` (`@TempDir` для логов, `Clock` не нужен — время передаётся параметром)

**Interfaces:**
- Consumes: `AgentRunEntityService`, `AgentProcessRegistry`, `AppProperties`.
- Produces: `@Component AgentRunWatchdog`: `@Scheduled(fixedDelayString = "${app.agent.watchdog-interval:PT10S}") void tick()` (подписывается на `check(Instant.now())`, ошибки — `log.error`, цикл не падает); `Mono<Void> check(Instant now)`.

`check(now)` по шагам (каждый шаг изолирован `onErrorResume` + лог):
1. **Сверка локальных процессов:** `rows = findAllByIds(registry.ids())`; для каждого id из реестра — строки нет, или `active == false`, или `stopRequested == true` → если строка активна, `finishIfActive(id, STOPPED, null, null)`; затем `registry.destroy(id)` на `boundedElastic`.
2. **Свои осиротевшие запросы остановки:** активные строки с `instanceId == self`, `stopRequested == true` и без процесса в реестре → `finishIfActive(id, STOPPED, null, "Процесс агента недоступен после перезапуска сервера")`.
3. **Простой:** для всех `findActive()` — `lastActivity = mtime(logFile)` (если файла нет — `startedAt`), `now − lastActivity > idleTimeout` → `finishIfActive(id, STOPPED, null, "Нет активности в логе дольше " + idleTimeout)`; если обновлено и процесс локальный — `registry.destroy(id)`.

- [ ] **Step 1: Write the failing tests** (мок `AgentRunEntityService`/`AgentProcessRegistry`, лог-файлы во `@TempDir`):
  - `testKillsProcessWhenStopRequested`; `testKillsProcessWithoutRow` (строки нет — `destroy`, `finishIfActive` не вызван); `testKillsProcessWhenRowInactive`.
  - `testOrphanStopRequestedOwnInstance` → `STOPPED` с сообщением; чужой `instanceId` → не трогается.
  - `testIdleRunStopped`: лог изменён 31 мин назад, `idleTimeout=30m` → `finishIfActive(.., STOPPED, null, contains("Нет активности"))`; `testActiveRunUntouched`: лог изменён 1 мин назад → вызовов `finishIfActive` нет; `testMissingLogUsesStartedAt` (оба варианта: старше/моложе порога); `testIdleLocalProcessDestroyed`.
  - `testStepFailureDoesNotBreakOthers`: исключение на шаге 1 не мешает шагу 3.
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentRunWatchdogTest'` — Expected: FAIL.
- [ ] **Step 3: Implement**; чтение mtime — на `boundedElastic`.
- [ ] **Step 4: Run** — Expected: PASS; затем `./gradlew test` — Expected: PASS.
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Add agent run watchdog for idle and stop requests"`

---

### Task 7: AgentRunController и маппер результата

**Files:**
- Create: `controller/AgentRunController.java`, `mapper/function/AgentRunResultMapper.java`
- Test: `controller/AgentRunControllerTest.java` (`@WebFluxTest` + `@ContextConfiguration(classes = {AgentRunController, GlobalExceptionHandler, ReactiveContextFilter, AgentRunResultMapper, AgentRunEntityMapperImpl})`, `@MockitoBean AgentRunService`, `AgentLogService`)

**Interfaces:**
- Consumes: `AgentRunService`, `AgentLogService` (Task 5), `AgentRunEntityMapper` (Task 2).
- Produces: `AgentRunResultMapper.viewToResponseDto(AgentRunView): AgentRunResponseDto` (entity-маппер + `taskTitle`); `@RestController @RequestMapping("/api/v1/agent/run")`:
  - `GET ""` (`taskId`, `status`, `active` — необязательные `@RequestParam`) → `Flux<AgentRunResponseDto>`
  - `GET "/{id}"` → `Mono<AgentRunResponseDto>`
  - `GET "/{id}/log"` (`tail` необязательный) → `Mono<String>`, `produces = "text/plain;charset=UTF-8"`
  - `POST "/{id}/stop"` → `Mono<AgentRunResponseDto>` (200)
  - Все методы с `@Operation(summary=…)` на русском; `@Tag(name = "Запуски агентов")`.

- [ ] **Step 1: Write the failing tests:** `GET /api/v1/agent/run?active=true&status=RUNNING` передаёт в сервис `(null, RUNNING, true)` и отдаёт JSON с `id`, `status`, `active`, `taskTitle`, `stopRequested`; неизвестный `status=BAD` → 400; `GET /{id}` 200 и 404 (`NotFoundException`); `GET /{id}/log` → 200, `Content-Type: text/plain;charset=UTF-8`, тело совпадает; `tail=0` → 422 (сервис возвращает `ValidationException`); `POST /{id}/stop` → 200 с `status: STOPPED`; неактивный → 409 с `userMessage` «Агент уже не работает».
- [ ] **Step 2: Run:** `./gradlew test --tests '*AgentRunControllerTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** контроллер и маппер.
- [ ] **Step 4: Run** — Expected: PASS; затем `./gradlew build` — Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit:** `git add -A src && git commit -m "Add agent run REST controller"`

---

### Task 8: Frontend — типы, API, хуки

**Files:**
- Modify: `frontend/src/api/types.ts`, `api/client.ts`, `hooks.ts`
- Test: `frontend/src/api/client.test.ts` (создать), `frontend/src/hooks.test.tsx` (создать)

**Interfaces:**
- Produces:
  - `type AgentRunStatus = 'RUNNING' | 'SUCCESS' | 'FAILED' | 'STOPPED'`; `AgentRun` расширяется полями `id`, `taskTitle?`, `agentId`, `model?`, `status`, `active`, `stopRequested`, `exitCode?`, `finishedAt?`, `error?`, `instanceId` (прежние `taskId`, `pid`, `startedAt`, `logFile` остаются).
  - `api.listAgentRuns(filter?: { taskId?: string; status?: AgentRunStatus; active?: boolean }): Promise<AgentRun[]>`; `api.stopAgentRun(id): Promise<AgentRun>` (`POST /api/v1/agent/run/{id}/stop`); `api.getAgentRunLog(id): Promise<string>` (текст, ошибки — тот же `ApiError`).
  - Хуки: `useAgentRuns(filter?)` (`queryKey ['agent-runs', filter]`, `refetchInterval: 3_000`), `useActiveAgentRunCount(): number` (запрос с `active: true`, `refetchInterval: 5_000`), `useStopAgentRun()` (мутация; после успеха и ошибки инвалидирует `['agent-runs']`, ошибка — `useToast`), `useAgentRunLog(id: string | null, active: boolean)` (`enabled: !!id`, `refetchInterval: active ? 2_000 : false`).

- [ ] **Step 1: Write the failing tests:** `listAgentRuns({ active: true, status: 'RUNNING' })` вызывает `fetch('/api/v1/agent/run?status=RUNNING&active=true')`; пустой фильтр — без `?`; `stopAgentRun('r1')` — `POST /api/v1/agent/run/r1/stop`; `getAgentRunLog` возвращает текст; ответ 409 `{message}` → `ApiError` с этим сообщением; `useStopAgentRun` при 409 показывает сообщение в toast (через `ToastProvider`).
- [ ] **Step 2: Run:** `cd frontend && npx vitest run src/api/client.test.ts src/hooks.test.tsx` — Expected: FAIL.
- [ ] **Step 3: Implement** (`request` для JSON оставить, для текста — отдельная ветка с тем же разбором ошибок).
- [ ] **Step 4: Run** — Expected: PASS; `npm test` — Expected: PASS.
- [ ] **Step 5: Commit:** `git add -A frontend/src && git commit -m "Add agent runs API client and hooks"`

---

### Task 9: Frontend — страница запусков, лог, переключение вида

**Files:**
- Create: `assets/runs-list.svg` (значок списка из `docs/specification/uix/agent-runs.html`, `#list`), `components/StopCross.tsx`, `components/AgentRunStatusBadge.tsx`, `components/AgentRunsButton.tsx`, `components/AgentRunsPage.tsx`, `components/AgentRunLog.tsx`
- Modify: `App.tsx`, `components/ConfirmDialog.tsx` (необязательные пропсы `confirmLabel = 'Удалить'`), `styles.css` (стили и `--danger: #d92d20` — скопировать из `docs/specification/uix/agent-runs.html`: `.panel`, `.pill`, `.st--*`, `.stop-icon`, `.back`, `.list-btn`, `.log*`)
- Test: `components/AgentRunsPage.test.tsx`, `components/AgentRunLog.test.tsx`, `components/AgentRunStatusBadge.test.tsx`, дополнить `App.test.tsx`

**Interfaces:**
- Consumes: хуки и типы Task 8, `ConfirmDialog`, `useToast`.
- Produces:
  - `AgentRunStatusBadge({ run }: { run: AgentRun })` — текст `RUNNING`/`SUCCESS`/`FAILED`/`STOPPED`; для `active && stopRequested` — «останавливается…» с классом `st--stopping`.
  - `StopCross({ onClick, disabled }: …)` — кнопка `aria-label="Остановить агента"` (disabled: `title="Остановка запрошена"`), SVG «от руки» из макета.
  - `AgentRunsButton({ activeCount, onClick })` — круглая кнопка `aria-label="Запуски агентов"` с бейджем числа (бейдж скрыт при 0).
  - `AgentRunsPage({ onBack })` — кнопка «← Доска» (`aria-label="Вернуться к доске"`), заголовок «Запуски агентов», фильтры-пилюли (Все / Активные / Успешные / Ошибки / Остановленные → фильтр `useAgentRuns`), таблица с группами «Активные»/«Завершённые», колонки: задача (для `taskId == null` — «Все задачи без метки Manual»), агент/модель, статус (+ «код N» под статусом завершённых), запущен/длительность, иконка остановки только у `active`. Клик по строке выбирает запуск и открывает `AgentRunLog` рядом (сжимает таблицу). Остановка — через `ConfirmDialog` (`title="Остановить агента?"`, `confirmLabel="Остановить"`).
  - `AgentRunLog({ run, onClose }: …)` — шапка (задача, статус, агент/модель, pid, экземпляр, файл лога), текстовая кнопка «Остановить» у активного запуска (тот же диалог), моноширинный текст лога из `useAgentRunLog(run.id, run.active)`, «следить за концом» (чекбокс, по умолчанию включён, автопрокрутка вниз).
  - `App.tsx`: состояние `view: 'board' | 'runs'`; на доске — кнопки «Добавить задачу», запуск агента и `AgentRunsButton` (справа, `margin-left: auto`); на странице запусков в верхней панели **только** «← Доска» (нет «Добавить задачу» и запуска агента); возврат на доску работает и при открытом логе.

- [ ] **Step 1: Write the failing tests** (Vitest + Testing Library, `fetch` через `vi.stubGlobal`, как в `App.test.tsx`):
  - `AgentRunStatusBadge`: четыре статуса и «останавливается…».
  - `AgentRunsPage`: две активные и две завершённые строки → группы и порядок; кнопка «Остановить агента» есть только у активных, у `stopRequested` — disabled; клик → диалог «Остановить агента?» → «Остановить» → `POST …/stop`; «Отмена» — запроса нет; клик по строке открывает лог (`GET …/log`); код выхода показан у завершённых; фильтр «Активные» делает запрос с `active=true`; запуск «по всем» показан как «Все задачи без метки Manual».
  - `AgentRunLog`: показывает текст лога; для неактивного запуска нет кнопки остановки и нет повторных запросов.
  - `App`: кнопка «Запуски агентов» с бейджем числа активных → страница; на странице нет кнопок «Добавить задачу» и «Запустить агента для задач без метки Manual», есть «Вернуться к доске»; клик по ней (в том числе при открытом логе) возвращает доску.
- [ ] **Step 2: Run:** `cd frontend && npx vitest run` — Expected: FAIL.
- [ ] **Step 3: Implement** по макету `docs/specification/uix/agent-runs.html` (сверять внешний вид в браузере).
- [ ] **Step 4: Run:** `cd frontend && npm test && npm run build` — Expected: PASS и сборка без ошибок типов.
- [ ] **Step 5: Commit:** `git add -A frontend/src && git commit -m "Add agent runs page with log and stop"`

---

### Task 10: Документация и итоговая проверка

**Files:**
- Modify: `README.md` (раздел «Запуск агентов из интерфейса»: таблица запусков, страница «Запуски агентов», статусы, остановка, наблюдатель и настройки `app.agent.watchdog-interval/idle-timeout/stop-timeout/log-tail-kb`, `app.instance-id`; раздел «Несколько экземпляров backend»: общая БД, общий том для `app.agent.log-dir`, доступный `app.agent.working-dir`, остановка с задержкой до `watchdog-interval`, осиротевшие запуски закрываются по простоя лога; предупреждение о безопасности для остановки и логов).

- [ ] **Step 1: Update README** по описанному выше.
- [ ] **Step 2: Run full verification:** `./gradlew build` — Expected: BUILD SUCCESSFUL; `cd frontend && npm ci && npm test && npm run build` — Expected: все тесты проходят.
- [ ] **Step 3: Manual check** (docker compose up postgres, `./gradlew bootRun`, `npm run dev`): запустить агента на двух задачах → страница запусков показывает две строки `RUNNING`; повторный запуск той же задачи → 409; крестик в строке → подтверждение → `STOPPED`, `active=false`, процесс завершён; лог открывается и обновляется; для зависшего запуска (установить `APP_AGENT_IDLE_TIMEOUT=PT1M`, процесс без вывода) через ≈1 мин статус `STOPPED` с причиной. Сверить вид с `docs/specification/uix/agent-runs.html`.
- [ ] **Step 4: Commit:** `git add -A README.md && git commit -m "Document agent runs and multi-instance setup"`

---

## Self-Review

- **Spec coverage:** п. 32 (таблица, статусы, индексы, onExit, условные обновления) — Tasks 1, 2, 4; п. 33 (несколько экземпляров, `instance_id`, общий диск) — Tasks 1, 5, 6, 10; п. 34 (остановка, наблюдатель, API чтения/лога) — Tasks 3, 5, 6, 7; п. 35 (страница, кнопка «← Доска», красный крестик, лог, подтверждение, отсутствие лишних кнопок) — Tasks 8, 9; критерии приёмки — Tasks 4–9 и ручная проверка Task 10; миграция `1.4` — Task 1.
- **Типы:** `AgentRunEntity`/`AgentRunStatus`/`AgentRunResponseDto` одинаковы во всех задачах; `finishIfActive(UUID, AgentRunStatus, Integer, String): Mono<Boolean>` используется в Tasks 4–6 с той же сигнатурой; репозиторий принимает `String status` и `Long finishedAt`.
- **Принятые решения (отсутствуют в спеке, проверить):** стабильный `instance-id` = `hostname:port` (иначе осиротевшие запросы остановки после рестарта не закрываются); каскадное удаление запусков вместе с задачей (процесс убивается шагом 1 наблюдателя); значение `tail` — в КБ, максимум 2048; `taskTitle` подставляется сервисом списка; запуск «по всем» отображается как «Все задачи без метки Manual».
