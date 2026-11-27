# Рабочие области, ключи задач и каталог агента Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ввести рабочие области (`workspace`) с кодом, ключи задач `TEAM-1`, каталог агента на задачу с хуками и новую главную страницу с боковой панелью областей.

**Architecture:** Новая таблица `workspace` со счётчиком номеров (атомарный `UPDATE … RETURNING`); `task` получает `workspace_id`, `number`, `created_by_agent`, а код области подгружается в `TaskEntity` read-only-полем через join. Каталог задачи создаёт `TaskDirectoryService` (пустая папка + хуки из `application.yml`), его вызывает `AgentLaunchService`. Frontend держит выбранную область в `?workspace=` и фильтрует уже загруженные задачи на клиенте.

**Tech Stack:** Java 21, Spring Boot 3.5 (WebFlux, R2DBC), Liquibase, MapStruct, Spring AI MCP; React 19 + TypeScript + Vite, TanStack Query, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-27-task-workspaces-design.md` (требования — п. 36–41 в `docs/tasks/2026-10-21-ai-task-tracker.md`, макет — `docs/specification/uix/workspaces.html`). Исполнитель читает оба.

## Global Constraints

- Код области: `^[A-Z][A-Z0-9]{0,9}$`, при создании приводится к верхнему регистру, после создания не меняется; ключ задачи — `<code>-<number>`, вычисляется, не хранится.
- Номер выдаётся одним `UPDATE workspace SET next_number = next_number + 1 … RETURNING next_number - 1` в транзакции создания задачи; не переиспользуется.
- Область по умолчанию хранится на сервере, ровно одна (`workspace.is_default`, частичный уникальный индекс `where is_default`).
- Путь каталога задачи: `<app.agent.task-dir.root>/<CODE>/<CODE>-<N>`, нормализуется и обязан оставаться внутри корня.
- В БД и API команды хуков не хранятся; хуки — списки аргументов без shell из `app.agent.task-dir.hooks.*`, плейсхолдеры `{taskKey}`, `{workspaceCode}`, `{directory}`, env `TASK_KEY`, `WORKSPACE_CODE`.
- Кнопка запуска агентов — пакетная: по агенту на подходящую задачу выбранной области (или всех областей); подходящая = не Manual, статус `BACKLOG`/`ANALYSE`/`IN_PROGRESS`/`CHECKING`, нет активного запуска; лимит активных запусков `app.agent.max-concurrent` = 10; `app.agent.all-prompt` удаляется.
- Агент меняет `manual` только у задач с `created_by_agent = true`; для остальных Manual-задач запрет прежний.
- Правила проекта: реактивный стек без `block()`; запись под `@Transactional`; Liquibase — новые changeSet'ы (применённые 1.0–1.4 не править), `<comment>`, `remarks`, `<rollback>`; комментарии/Javadoc/логи/сообщения на русском (`message` исключений — английский, `userMessage` — русский); MapStruct, Lombok, `@RequiredArgsConstructor`; тесты `@DisplayName("Класс Xxx")`, `@Nested`, `StepVerifier`, `@MockitoBean`.
- Frontend: палитра из 4 цветов (CSS-переменные `styles.css`), без новых зависимостей и роутера; колонка `IN_PROGRESS` подписана «In Progress» (уже сделано).
- Коммиты: короткие английские `Add …` / `Fix …`. Файлы `styles.css`, `*.md` проекта — CRLF: править так, чтобы не менять переводы строк.

## Review Focus

1. Код области в нижнем регистре, с пробелами/кириллицей/11 символами/пустой — нормализуется или отклоняется 422, а не создаётся (Task 2).
2. Попытка снять `isDefault` у единственной области по умолчанию или удалить её — 409, система не остаётся без области по умолчанию (Task 2, 3).
3. Ключ `team-1`, `TEAM-`, `TEAM-0`, `TEAM-abc`, `1`, пустая строка в MCP — понятная ошибка tool, не 500 (Task 5).
4. Код области/ключ с `..`, `/`, `\` (повреждённые данные) не выводит путь за корень; зависший хук убивается по таймауту (Task 6).
5. Удаление/DONE у задачи, у которой каталога нет или есть активный запуск, не падает и не стирает каталог работающего агента (Task 8).
6. Пакетный запуск: нет подходящих задач (200 с нулями), лимит уже исчерпан активными запусками, падение хука у одной задачи не прерывает остальные, Manual и `REVISION` не запускаются (Task 7).

---

## File Structure

Backend (`src/main/java/com/tgu/tasktracker/`):
- `dao/model/entity/WorkspaceEntity.java`, `dao/repository/WorkspaceR2dbcRepository.java`, `service/entity/WorkspaceEntityService.java`, `mapper/entity/WorkspaceEntityMapper.java`, `model/request/WorkspaceRequestDto.java`, `model/response/WorkspaceResponseDto.java`, `controller/WorkspaceController.java`, `utils/validator/WorkspaceValidator.java` — область.
- `utils/TaskKeyUtils.java` — форматирование и разбор ключа.
- `service/TaskDirectoryService.java` — каталог задачи и хуки.
- Изменяются: `TaskEntity`, `TaskR2dbcRepository`, `TaskEntityService`, `TaskBoardService`, `TaskRequestDto`, `TaskResponseDto`, `TaskEntityMapper`, `TaskMcpTools`, `AgentRunEntity`, `AgentRunResponseDto`, `AgentLaunchService`, `AgentController`, `AgentProcessStarter`, `AppProperties`.
- Миграции `src/main/resources/db/changelog/init/`: `changelog-1.5-create_table-workspace.xml`, `changelog-1.6-add_columns-task-workspace.xml`, `changelog-1.7-add_column-agent_run-directory_path.xml`; подключить в `changelog-master.xml`.

Frontend (`frontend/src/`): `api/types.ts`, `api/client.ts`, `hooks.ts`, `test/fixtures.ts`, `App.tsx`, `components/WorkspaceSidebar.tsx`, `components/WorkspacesPage.tsx`, `components/WorkspaceForm.tsx`, `components/TaskCard.tsx`, `components/TaskForm.tsx`, `components/CreateTaskModal.tsx`, `components/TaskModal.tsx`, `components/AgentRunsPage.tsx`, `styles.css` + тесты рядом.

---

### Task 1: Миграции БД

**Files:**
- Create: три файла `changelog-1.5…`, `1.6…`, `1.7…` (см. File Structure)
- Modify: `src/main/resources/db/changelog/changelog-master.xml`

**Interfaces:**
- Produces: таблица `workspace(id, code, name, description, owner, manual, is_default, next_number, аудит)`; `task.workspace_id`, `task.number`, `task.created_by_agent`; `agent_run.directory_path`.

- [ ] **Step 1: `changelog-1.5-create_table-workspace.xml`** — один changeSet (`id` = имя файла): колонки как в спеке («Данные»), `code varchar(10)` с unique index, `next_number bigint default 1`, `is_default boolean default false`, частичный unique index по `is_default` `where is_default` (`<sql dbms="postgresql">`), `remarks` на каждой колонке, `<rollback>` с `dropTable`. Аудит-колонки по образцу `changelog-1.4`.
- [ ] **Step 2: `changelog-1.6-add_columns-task-workspace.xml`** — один changeSet из последовательных шагов: (1) вставить область `TASK` (`name` «Задачи по умолчанию», `is_default = true`); (2) добавить `task.workspace_id uuid` и `task.number bigint` nullable, `task.created_by_agent boolean not null default false`; (3) `UPDATE task` — `workspace_id` = id области `TASK`, `number` = `row_number() over (order by create_time, id)`; (4) `workspace.next_number = (select coalesce(max(number),0)+1 from task)` для `TASK`; (5) сделать колонки `not null`, добавить FK `fk_task_workspace` и unique `uq_task_workspace_number (workspace_id, number)`. `<rollback>` удаляет FK, unique, колонки и строку `TASK`.
- [ ] **Step 3: `changelog-1.7-add_column-agent_run-directory_path.xml`** — `agent_run.directory_path varchar(1024)` nullable, rollback `dropColumn`.
- [ ] **Step 4:** подключить три файла в `changelog-master.xml` после 1.4.
- [ ] **Step 5: Проверить на БД с данными.** `docker compose up -d postgres`; на копии БД с задачами (до миграции) запустить `./gradlew bootRun` и убедиться, что приложение стартует, а `select code, is_default, next_number from workspace` даёт `TASK | t | N+1`, а у задач нет null в `workspace_id/number`. Остановить приложение.
- [ ] **Step 6: Commit** `Add workspace migrations`.

---

### Task 2: Область — entity, репозиторий, сервис, валидатор

**Files:**
- Create: `WorkspaceEntity`, `WorkspaceR2dbcRepository`, `WorkspaceEntityService`, `WorkspaceValidator`, `utils/TaskKeyUtils`
- Test: `service/entity/WorkspaceEntityServiceTest`, `utils/validator/WorkspaceValidatorTest`, `utils/TaskKeyUtilsTest`

**Interfaces:**
- Produces:
  - `WorkspaceEntity extends BaseEntity` с полями `code`, `name`, `description`, `owner` (String), `manual`, `isDefault` (Boolean), `nextNumber` (Long), `@Table("workspace")`, `@Column` на каждом.
  - `TaskKeyUtils.format(String code, long number): String`; `TaskKeyUtils.parse(String key): ParsedKey` (`record ParsedKey(String code, long number)`), приводит код к верхнему регистру, при неверном формате — `ValidationException`.
  - `WorkspaceValidator implements DefaultPayloadValidator<WorkspaceEntity>`: `code` по регэкспу, `name` не пуст и ≤128, `description` ≤ 4000; ошибка — `ValidationException`.
  - `WorkspaceEntityService extends BaseEntityService<WorkspaceEntity, UUID>`:
    - `Mono<WorkspaceEntity> getById(UUID id)` / `getByCode(String code)` (NotFound);
    - `Flux<WorkspaceEntity> findAllWithTaskCount()` — сущности плюс число задач (см. DTO ниже: хранить в `@ReadOnlyProperty @Column("tasks_count") Long tasksCount` и заполнять отдельным `@Query` с `left join task … group by`);
    - `Mono<WorkspaceEntity> createWorkspace(WorkspaceEntity w)` — `code` в верхний регистр, validate, уникальность (дубликат → `ImpossibleOperationException`), `nextNumber = 1`, `isDefault = false`;
    - `Mono<WorkspaceEntity> updateWorkspace(UUID id, WorkspaceEntity source)` — меняет только `name/description/owner/manual`; `isDefault=true` переключает область по умолчанию (сначала снять флаг у прежней, затем поставить), `isDefault=false` у текущей области по умолчанию → `ImpossibleOperationException`;
    - `Mono<Long> allocateNumber(UUID workspaceId)` — репозиторный `@Query("update workspace set next_number = next_number + 1 where id = :id returning next_number - 1") Mono<Long>`;
    - `Mono<Void> deleteWorkspace(UUID id)` — запрещено при наличии задач и для области по умолчанию (`ImpossibleOperationException`).

- [ ] **Step 1: Тесты `TaskKeyUtilsTest`:** `format("TEAM", 7)` = `"TEAM-7"`; `parse("team-12")` = `("TEAM", 12)`; `parse` отклоняет `""`, `"TEAM"`, `"TEAM-"`, `"TEAM-0"`, `"TEAM-abc"`, `"-1"`, `"TOOLONGCODE1-1"`, `"TEAM-1-2"`, `null` (`ValidationException`).
- [ ] **Step 2: Тесты `WorkspaceValidatorTest`:** допустимы `T`, `TEAM`, `TEAMCVSI`, `A1B2C3D4E5`; отклоняются `""`, `"1ABC"`, `"TOOLONGCODE1"`, `"TE AM"`, `"КОМАНДА"`, `"TEAM-1"`; пустое/длинное имя.
- [ ] **Step 3: Тесты `WorkspaceEntityServiceTest`** (`@SpringJUnitConfig` + `@MockitoBean WorkspaceR2dbcRepository`): `createWorkspace` приводит `team` к `TEAM`, ставит `nextNumber=1`, `isDefault=false`; дубликат кода → `ImpossibleOperationException`; `updateWorkspace` не меняет `code` и `nextNumber`; смена области по умолчанию вызывает сначала снятие флага, затем установку (`InOrder`); снятие флага у текущей по умолчанию → `ImpossibleOperationException`; `deleteWorkspace` отклоняет область с задачами и область по умолчанию, удаляет пустую; `allocateNumber` делегирует репозиторию.
- [ ] **Step 4: Запустить** `./gradlew test --tests "*TaskKeyUtilsTest" --tests "*WorkspaceValidatorTest" --tests "*WorkspaceEntityServiceTest"` — FAIL (классов нет).
- [ ] **Step 5: Реализовать** классы по Interfaces (стиль `TaskEntityService`: `@Transactional` на записи, `Mono.deferContextual(Mono::just)`, логи на русском с `workspaceId`). Репозиторий: `existsByCode`, `countTasks(UUID)` (`select count(*) from task where workspace_id = :id`), `clearDefault()` (`update workspace set is_default = false where is_default`), `setDefault(UUID)`, `allocateNumber`.
- [ ] **Step 6: Запустить те же тесты** — PASS.
- [ ] **Step 7: Commit** `Add workspace entity, service and validation`.

---

### Task 3: REST рабочих областей

**Files:**
- Create: `WorkspaceRequestDto`, `WorkspaceResponseDto`, `WorkspaceEntityMapper`, `WorkspaceController`
- Test: `controller/WorkspaceControllerTest`, `mapper/entity/WorkspaceEntityMapperTest`

**Interfaces:**
- Consumes: `WorkspaceEntityService` (Task 2).
- Produces: `/api/v1/workspace`: `POST` (201), `GET` (список с `tasksCount`), `GET /{id}`, `PUT /{id}`, `DELETE /{id}` (204). `WorkspaceRequestDto`: `code`, `name`, `description`, `owner`, `manual`, `isDefault`. `WorkspaceResponseDto`: `id`, `code`, `name`, `description`, `owner`, `manual`, `isDefault`, `tasksCount`, `createTime`, `lastModifyTime` (`@Schema`, аудит — `READ_ONLY`; `nextNumber` не отдаётся). TypeScript-контракт тот же (Task 9).

- [ ] **Step 1: Тесты контроллера** (`@WebFluxTest(WorkspaceController.class)` + `WorkspaceEntityMapperImpl`, `@MockitoBean WorkspaceEntityService`): создание → 201 и поля ответа; `PUT` не передаёт `code` в сервис (`code` из запроса игнорируется — проверить `ArgumentCaptor`); `ValidationException` → 422; дубликат → 409; `DELETE` пустой → 204, с задачами → 409; `GET /{id}` неизвестный → 404.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*WorkspaceControllerTest"` — FAIL.
- [ ] **Step 3: Реализовать** DTO, `WorkspaceEntityMapper extends BaseEntityMapper<WorkspaceEntity>` (`requestDtoToEntity`, `entityToResponseDto`, `patchEntityFromEntity`, игнорируя `id`, `code`, `nextNumber`, аудит) и контроллер (тонкий, по образцу `TaskController`, `@Tag(name = "Рабочие области")`).
- [ ] **Step 4: Запустить** тесты — PASS; `./gradlew build -x test` — компилируется.
- [ ] **Step 5: Commit** `Add workspace REST API`.

---

### Task 4: Задача принадлежит области: номер, ключ, наследование Manual

**Files:**
- Modify: `TaskEntity`, `TaskR2dbcRepository`, `TaskEntityService`, `TaskBoardService`, `TaskRequestDto`, `TaskResponseDto`, `TaskEntityMapper`, `TaskResultMapper` (если нужно), `TaskController`
- Test: `TaskBoardServiceTest`, `TaskControllerTest`, `TaskEntityMapperTest` (расширить)

**Interfaces:**
- Consumes: `WorkspaceEntityService.getById`, `allocateNumber`.
- Produces:
  - `TaskEntity`: `workspaceId` (`UUID`), `number` (`Long`), `createdByAgent` (`Boolean`), `@ReadOnlyProperty @Column("workspace_code") String workspaceCode`.
  - Все SELECT'ы `TaskR2dbcRepository` присоединяют `workspace` и возвращают `workspace_code`; добавить `findFullById(UUID)` (с `icon_data`) и перевести `TaskEntityService.getById` на него. `findAllLight*` получают колонки `workspace_id, number, created_by_agent, workspace_code`.
  - `TaskBoardService.createTask(TaskEntity task, ActorType actor)` — вместо одноаргументного (все вызовы обновить): загружает область по `task.workspaceId`, выдаёт номер, при `task.manual == null` берёт `workspace.manual`, `createdByAgent = actor == AGENT`, проставляет `workspaceCode`; `workspaceId` задачи после создания не меняется (`updateTask` его игнорирует).
  - `TaskRequestDto.workspaceId` (обязателен при создании), `TaskRequestDto.manual` остаётся `Boolean` (null = унаследовать). `TaskResponseDto`: `workspaceId`, `workspaceCode`, `number`, `key`, `createdByAgent`; `key` строится `TaskKeyUtils.format` в `TaskEntityMapper` (default-метод).

- [ ] **Step 1: Тесты `TaskBoardServiceTest`:** создание в области `TEAM` с `manual=null` при `workspace.manual=true` → задача Manual; явное `false` побеждает; номер берётся из `allocateNumber` и пишется в задачу; `workspaceId=null` → `ValidationException`; неизвестная область → `NotFoundException`; `actor=AGENT` ставит `createdByAgent=true`, `HUMAN` — `false`; `updateTask` не меняет `workspaceId`/`number`.
- [ ] **Step 2: Тесты контроллера/маппера:** `POST /api/v1/task` без `workspaceId` → 422; ответ содержит `key` вида `TEAM-1`, `workspaceCode`, `number`.
- [ ] **Step 3: Запустить** `./gradlew test --tests "*TaskBoardServiceTest" --tests "*TaskControllerTest" --tests "*TaskEntityMapperTest"` — FAIL.
- [ ] **Step 4: Реализовать** изменения по Interfaces. `TaskValidator` дополнить проверкой `workspaceId` только для создания (в `createTask`).
- [ ] **Step 5: Запустить** весь набор `./gradlew test` — PASS (исправить затронутые существующие тесты и `TestHelper`: задачи теперь с `workspaceId`).
- [ ] **Step 6: Commit** `Add workspace and key to tasks`.

---

### Task 5: MCP — ключи, область, manual у созданных агентом задач

**Files:**
- Modify: `mcp/TaskMcpTools`, `service/entity/TaskEntityService`, `TaskBoardService`, `utils/ParseUtils`
- Test: `mcp/TaskMcpToolsTest`, `service/entity/TaskEntityServiceTest`, `ParseUtilsTest`

**Interfaces:**
- Consumes: `TaskKeyUtils.parse`, `WorkspaceEntityService.getByCode` (Task 2), `TaskBoardService.createTask(task, actor)` (Task 4).
- Produces:
  - `TaskEntityService.resolveId(String idOrKey): Mono<UUID>` — UUID разбирается как есть, иначе по ключу (`@Query "select t.id from task t join workspace w … where w.code = :code and t.number = :number"`); не найдено → `NotFoundException` («Задача не найдена: TEAM-1»), неверный формат → `ValidationException`.
  - MCP: параметр `taskId` всех инструментов принимает UUID или ключ (через `resolveId`); `create_task(workspaceCode, title, description?, dueDate?, manual?)`; `update_task(…, manual?)`; `list_tasks(status?, workspaceCode?)`; ответы содержат `key`.
  - `TaskBoardService.changeManualByAgent(UUID taskId, boolean manual): Mono<TaskEntity>` — только при `createdByAgent = true`, иначе `ImpossibleOperationException` (английское `message`, русское `userMessage`). `update_task` с `manual` использует его **до** проверки Manual; прочие поля Manual-задачи агент меняет, только если метка снята.
  - Описания tools (английские) упоминают ключи и правило `manual`.

- [ ] **Step 1: Тесты** (`TaskMcpToolsTest`, `TaskEntityServiceTest`): `get_task("TEAM-1")` и по UUID возвращают одно и то же; `get_task("team-1")` работает; `"TEAM-"`, `"TEAM-0"`, `"abc"` → `isError`/`ValidationException`; неизвестный `TEAM-99` → NotFound; `create_task("TEAM", …)` создаёт с `actor=AGENT`; `create_task` с неизвестным `workspaceCode` → ошибка; в Manual-области задача создаётся Manual, и `update_task(id, manual=false)` снимает метку; для задачи человека (`createdByAgent=false`) `update_task(manual=false)` → ошибка; `list_tasks(workspaceCode="TEAM")` фильтрует.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*TaskMcpToolsTest" --tests "*TaskEntityServiceTest"` — FAIL.
- [ ] **Step 3: Реализовать** по Interfaces (фильтр `list_tasks` — по `workspaceCode` задач в `TaskBoardService.listTasks(status, workspaceCode)`; REST `GET /task` получает необязательный `workspaceId`).
- [ ] **Step 4: Обновить `docs/agent-guide.md`:** таблица инструментов (12 инструментов, новые параметры), раздел про ключи и правило `manual` для созданных агентом задач; проверка `tools/list` по-прежнему 12.
- [ ] **Step 5: Запустить** `./gradlew test` — PASS.
- [ ] **Step 6: Commit** `Add task keys and workspace support to MCP tools`.

---

### Task 6: Каталог задачи и хуки

**Files:**
- Create: `service/TaskDirectoryService`
- Modify: `config/properties/AppProperties` (`Agent.taskDir`), `service/AgentProcessStarter`, `src/main/resources/application.yml`
- Test: `service/TaskDirectoryServiceTest`, `service/AgentProcessStarterTest` (расширить)

**Interfaces:**
- Produces:
  - `AppProperties.Agent.TaskDir`: `root` (`"workspaces"`), `hookTimeout` (`Duration`, `PT5M`), `hooks` (`afterCreate`, `beforeRun`, `afterRun`, `beforeRemove` — `List<String>`, по умолчанию пусто).
  - `AgentProcessStarter.execute(List<String> command, Path workingDir, Map<String, String> env, Duration timeout): String` — запускает без shell, возвращает вывод, при коде ≠ 0 или таймауте убивает процесс (с потомками) и бросает `IOException`.
  - `TaskDirectoryService`:
    - `static Path resolve(Path root, String workspaceCode, long number): Path` — `root/CODE/CODE-N`, нормализует, бросает `ValidationException`, если результат вне `root`;
    - `Path pathFor(TaskEntity task)`;
    - `Mono<Path> prepare(TaskEntity task)` — создаёт каталог, при создании выполняет `afterCreate`, всегда `beforeRun`; ошибка `afterCreate` удаляет каталог и пробрасывается как `ImpossibleOperationException` («Не удалось подготовить каталог задачи …»);
    - `Mono<Void> afterRun(TaskEntity task)` — сбой логируется, не пробрасывается;
    - `Mono<Void> remove(TaskEntity task)` — `beforeRemove` (сбой логируется) и рекурсивное удаление; нет каталога — no-op.
  - Весь блокирующий I/O — `Schedulers.boundedElastic()`. Плейсхолдеры `{taskKey}`, `{workspaceCode}`, `{directory}` подставляются в аргументы; env `TASK_KEY`, `WORKSPACE_CODE`.

- [ ] **Step 1: Тесты `TaskDirectoryServiceTest`** (`@TempDir` как root, хуки — тестовая команда, пишущая в файл-маркер, например `java -version` недопустим: использовать маркерные скрипты через `AgentProcessStarter` мок): `resolve(root, "TEAM", 1)` = `root/TEAM/TEAM-1`; `resolve(root, "../x", 1)` и `"A/B"` → `ValidationException`; `prepare` создаёт каталог и вызывает `afterCreate` один раз и `beforeRun` при каждом вызове (второй вызов `afterCreate` не повторяет); падение `afterCreate` → каталога нет, ошибка; `afterRun` с падающим хуком завершается успешно; `remove` вызывает `beforeRemove`, удаляет каталог со вложенными файлами, на отсутствующем каталоге — успех; пустые хуки не запускаются; плейсхолдеры подставлены.
- [ ] **Step 2: Тесты `AgentProcessStarterTest`:** `execute` возвращает вывод успешной команды; ненулевой код → `IOException`; процесс дольше `timeout` убивается и даёт `IOException` (короткая команда ожидания, проверка по времени < 5 с).
- [ ] **Step 3: Запустить** `./gradlew test --tests "*TaskDirectoryServiceTest" --tests "*AgentProcessStarterTest"` — FAIL.
- [ ] **Step 4: Реализовать** по Interfaces; в `application.yml` добавить закомментированный пример `app.agent.task-dir` (root, hooks.after-create с `git clone`-примером).
- [ ] **Step 5: Запустить** те же тесты — PASS.
- [ ] **Step 6: Commit** `Add task directory service with hooks`.

---

### Task 7: Запуск агента в каталоге задачи

**Files:**
- Modify: `AgentRunEntity` (+`directoryPath`), `AgentRunResponseDto` (+`directoryPath`), `AgentLaunchService`, `AgentController`, `TaskBoardService` (`listAgentCandidates`), `AppProperties` (`maxConcurrent`, удалить `allPrompt`), `application.yml`; Create: `model/response/AgentBatchRunResponseDto`
- Test: `AgentLaunchServiceTest`, `AgentControllerTest`

**Interfaces:**
- Consumes: `TaskDirectoryService.pathFor/prepare/afterRun` (Task 6), `TaskEntity.workspaceCode/number` (Task 4).
- Produces:
  - `runForTask(UUID)`: порядок — регистрация запуска (`directory_path = pathFor(task)`, занимает частичный индекс) → `prepare` → старт процесса в этом каталоге; ошибка `prepare` переводит запуск в `FAILED` (`error` = текст) и пробрасывается.
  - После завершения процесса (`watchExit`) вызывается `afterRun` для задачи (по `task_id`); сбой не влияет на статус.
  - `runBatch(String workspaceCode): Mono<BatchRunResult>` (`record BatchRunResult(List<AgentRunEntity> runs, int eligible, int failed, int skippedByLimit)`; код необязателен, неизвестный → `NotFoundException`): выбирает подходящие задачи (не Manual; статусы `BACKLOG`, `ANALYSE`, `IN_PROGRESS`, `CHECKING`; нет активного запуска по `AgentRunEntityService.findActive()`), сортирует по `create_time`, берёт не больше `max(0, app.agent.max-concurrent − число активных запусков)`, остальные — `skippedByLimit`; запускает `runForTask` параллельно (`flatMap` с concurrency 4), сбой одной задачи считается в `failed` и не прерывает остальные. Выборка — `TaskBoardService.listAgentCandidates(String workspaceCode): Flux<TaskEntity>`.
  - `AppProperties.Agent.maxConcurrent` (`int`, 10, проверка ≥ 1); `allPrompt` и `runForAll` удаляются.
  - `POST /api/v1/agent/run?workspaceCode=` → `200 AgentBatchRunResponseDto { runs: AgentRunResponseDto[], eligible, started, failed, skippedByLimit }`.
  - `taskPrompt` получает плейсхолдер `{taskKey}`; в текст добавляется ключ задачи.

- [ ] **Step 1: Тесты `AgentLaunchServiceTest`:** процесс стартует с `workingDir = pathFor(task)`; `directory_path` записан в `agent_run`; `prepare` падает → запуск `FAILED`, процесс не стартовал; `afterRun` вызывается после завершения и его падение не меняет `SUCCESS`; в `taskPrompt` подставляется ключ. `runBatch("TEAM")`: из 5 задач (Manual, `DONE`, `REVISION`, с активным запуском, подходящая ×1) запускается только подходящая; `runBatch(null)` берёт задачи всех областей; лимит 10 при 8 активных и 8 подходящих → запущено 2, `skippedByLimit = 6`; лимит исчерпан → 0 запущено; нет подходящих → нули без ошибки; у одной задачи `prepare` падает → `failed = 1`, остальные запущены; неизвестный `workspaceCode` → `NotFoundException`; порядок запуска — по `create_time`.
- [ ] **Step 2: Тест `AgentControllerTest`:** `POST /api/v1/agent/run?workspaceCode=TEAM` передаёт код в сервис, без параметра — `null`; ответ 200 содержит `runs`, `eligible`, `started`, `failed`, `skippedByLimit`; неизвестный код → 404; у запуска задачи в `runs` есть `directoryPath`.
- [ ] **Step 3: Запустить** `./gradlew test --tests "*AgentLaunchServiceTest" --tests "*AgentControllerTest"` — FAIL.
- [ ] **Step 4: Реализовать** по Interfaces; существующие тесты запуска обновить под новый порядок.
- [ ] **Step 5: Запустить** `./gradlew test` — PASS.
- [ ] **Step 6: Commit** `Run agents in task directories`.

---

### Task 8: Очистка каталога при DONE и удалении задачи

**Files:**
- Modify: `TaskBoardService` (`changeStatus`, `deleteTask`), `AgentRunEntityService`/`AgentRunR2dbcRepository` (`existsActiveByTaskId`)
- Test: `TaskBoardServiceTest`

**Interfaces:**
- Consumes: `TaskDirectoryService.remove` (Task 6), `AgentRunEntityService.search(taskId, null, true)`.
- Produces: `changeStatus(…, DONE, …)` и `deleteTask` после успешной записи вызывают `remove(task)`, если у задачи нет активного запуска; при активном запуске — `warn` и пропуск; любая ошибка очистки логируется и не меняет результат операции.

- [ ] **Step 1: Тесты:** DONE без активного запуска вызывает `remove`; DONE с активным запуском — не вызывает; `remove` падает → `changeStatus` всё равно возвращает задачу; `deleteTask` вызывает `remove` для задачи с каталогом и успешно завершается для задачи без каталога; статус не `DONE` (например, `CHECKING`) каталог не трогает.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*TaskBoardServiceTest"` — FAIL.
- [ ] **Step 3: Реализовать** `onErrorResume` вокруг очистки; проверку активного запуска сделать одним запросом `exists`.
- [ ] **Step 4: Запустить** `./gradlew test` — PASS.
- [ ] **Step 5: Commit** `Clean task directories on done and delete`.

---

### Task 9: Frontend — типы, API, хуки областей

**Files:**
- Modify: `frontend/src/api/types.ts`, `api/client.ts`, `hooks.ts`, `test/fixtures.ts`
- Test: `api/client.test.ts`, `hooks.test.tsx`

**Interfaces:**
- Produces:
  - `Workspace { id, code, name, description?, owner?, manual, isDefault, tasksCount, createTime, lastModifyTime }`, `WorkspaceInput { code?, name, description?, owner?, manual?, isDefault? }`.
  - `Task` получает `workspaceId`, `workspaceCode`, `number`, `key`, `createdByAgent?`; `TaskInput` — `workspaceId?`.
  - `api.listWorkspaces()`, `api.createWorkspace(input)`, `api.updateWorkspace(id, input)`, `api.deleteWorkspace(id)`; `api.runAgents(workspaceCode?): Promise<BatchRunResult>` (`BatchRunResult { runs: AgentRun[]; eligible; started; failed; skippedByLimit }`), `api.runAgent(taskId)` без изменений.
  - Хуки: `WORKSPACES_KEY`, `useWorkspaces()`, `useSaveWorkspace()`, `useDeleteWorkspace()` (инвалидируют `WORKSPACES_KEY` и `TASKS_KEY`); добавить `useRunAgents()` — мутация пакетного запуска `(workspaceCode?: string)` → `BatchRunResult`; `useRunAgent` (одна задача) остаётся.
  - `fixtures.makeWorkspace(overrides)`; `makeTask` получает `workspaceId`, `workspaceCode: 'TEAM'`, `number`, `key`.

- [ ] **Step 1: Тесты:** `client.test.ts` — URL и тело запросов областей и `runAgents` с `workspaceCode` и без него; `hooks.test.tsx` — `useSaveWorkspace` инвалидирует кэш областей, `useDeleteWorkspace` показывает ошибку 409 из ответа.
- [ ] **Step 2: Запустить** `cd frontend && npm test -- --run src/api src/hooks.test.tsx` — FAIL.
- [ ] **Step 3: Реализовать** по Interfaces.
- [ ] **Step 4: Запустить** `npm test -- --run` и `npx tsc --noEmit` — PASS; существующие тесты поправить под новые поля фикстур.
- [ ] **Step 5: Commit** `Add workspace API client and hooks`.

---

### Task 10: Боковая панель и выбор области на главной странице

**Files:**
- Create: `components/WorkspaceSidebar.tsx`
- Modify: `App.tsx`, `components/Board.tsx` (заголовок), `styles.css`
- Test: `components/WorkspaceSidebar.test.tsx`, `App.test.tsx`

**Interfaces:**
- Consumes: `useWorkspaces`, `useTasks`, `Workspace`, `Task` (Task 9).
- Produces:
  - `WorkspaceSidebar({ workspaces, tasks, selected, onSelect, onManage })`, где `selected: string | 'all'` (`'all'` = общая доска, иначе `workspace.code`); счётчики считаются по `tasks`; ★ у `isDefault`; кнопка «Управление областями».
  - `App.tsx`: выбранная область = `?workspace=` из адреса, иначе область с `isDefault`, иначе `all`; смена выбора обновляет адрес через `history.replaceState` (без роутера); доска получает `tasks.filter(workspaceCode)`; заголовок справа в шапке — название области или «Все задачи»; шапка слева направо: «Добавить задачу», значок запуска агента, «Запуски агентов». Параметр с неизвестным кодом → область по умолчанию.
  - Стили по макету `docs/specification/uix/workspaces.html` (классы `.side`, `.item`, `.item--sel`, `.layout`); боковая панель сворачивается на узком экране (`@media (max-width: 900px)` — над доской, в строку).

- [ ] **Step 1: Тесты `WorkspaceSidebar.test.tsx`:** рендерит «Все задачи» и области со счётчиками; ★ только у области по умолчанию; клик вызывает `onSelect('TEAM')` / `onSelect('all')`; выбранный пункт имеет `item--sel` и `aria-current`; «Управление областями» вызывает `onManage`.
- [ ] **Step 2: Тесты `App.test.tsx`:** при открытии без параметра выбрана область по умолчанию и видны только её задачи; `?workspace=TEAMCVSI` выбирает её; `?workspace=NOPE` → область по умолчанию; клик «Все задачи» показывает задачи всех областей и меняет адрес на без параметра/`?workspace=all`.
- [ ] **Step 3: Запустить** `npm test -- --run src/components/WorkspaceSidebar.test.tsx src/App.test.tsx` — FAIL.
- [ ] **Step 4: Реализовать** по Interfaces.
- [ ] **Step 5: Запустить** `npm test -- --run && npm run build` — PASS.
- [ ] **Step 6: Commit** `Add workspace sidebar to board page`.

---

### Task 11: Карточка и полная карточка с ключом

**Files:**
- Modify: `components/TaskCard.tsx`, `components/TaskModal.tsx`, `components/AgentRunsPage.tsx`, `styles.css`
- Test: `TaskCard.test.tsx`, `TaskModal.test.tsx`, `AgentRunsPage.test.tsx`

**Interfaces:**
- Consumes: `Task.key`, `Task.workspaceCode`.
- Produces: `TaskCard` — props `showWorkspace?: boolean`; над названием ключ (`task-card__key`), при `showWorkspace` рядом метка области (`ws-tag`); структура карточки не меняется (иконка задачи слева, значок исполнителя под названием, запуск справа). `TaskModal` показывает ключ в заголовке. `AgentRunsPage` показывает ключ задачи и `directoryPath` (в панели лога, если есть).

- [ ] **Step 1: Тесты:** ключ `TEAM-7` виден на карточке; метка области только при `showWorkspace`; у Manual-задачи нет кнопки запуска (регресс); модалка показывает ключ; панель лога показывает `directoryPath`.
- [ ] **Step 2: Запустить** целевые тесты — FAIL. **Step 3: Реализовать.** **Step 4:** `npm test -- --run` — PASS.
- [ ] **Step 5: Commit** `Show task key and workspace on cards`.

---

### Task 12: Кнопка «Добавить задачу»: область из контекста доски

**Files:**
- Modify: `components/TaskForm.tsx`, `components/CreateTaskModal.tsx`, `App.tsx`
- Test: `TaskForm.test.tsx`, `CreateTaskModal.test.tsx` (новый)

**Interfaces:**
- Consumes: `useWorkspaces`, выбранная область из `App.tsx` (Task 10).
- Produces:
  - `CreateTaskModal({ onClose, workspace? })`, где `workspace?: Workspace` — область выбранной доски; `undefined` на «Все задачи». Заголовок окна: «Новая задача в TEAM» при `workspace`, иначе «Новая задача».
  - `TaskForm` получает `workspaces?: Workspace[]` (список для выбора; передаётся только на «Все задачи» при создании), `fixedWorkspace?: Workspace`, `defaultWorkspaceId?: string`. Если задан `fixedWorkspace`, поле области не рендерится и `TaskFormValues.workspaceId = fixedWorkspace.id`; иначе рендерится обязательный `select` «Рабочая область» (на «Все задачи» предвыбрана область с `isDefault`). При редактировании (`task` задан) поле области не показывается.
  - Чекбокс Manual инициализируется `workspace.manual` выбранной или фиксированной области; при смене области в списке обновляется, пока пользователь не менял чекбокс вручную.

- [ ] **Step 1: Тесты `TaskForm.test.tsx`:** с `fixedWorkspace` нет поля «Рабочая область», `onSubmit` получает `workspaceId` фиксированной области; со списком `workspaces` поле есть, предвыбрана область по умолчанию и отправляется выбранная; без выбранной области (пустое значение) форма не отправляется; выбор области с `manual=true` отмечает Manual, а после ручной смены чекбокса следующая смена области его не перезаписывает; `fixedWorkspace.manual=true` сразу отмечает Manual; при редактировании задачи поля области нет.
- [ ] **Step 2: Тесты `CreateTaskModal.test.tsx`:** с `workspace` заголовок «Новая задача в TEAM» и в `api.createTask` уходит его `workspaceId`; без `workspace` заголовок «Новая задача», виден список областей, уходит выбранный `workspaceId`; ошибка API показывается уведомлением.
- [ ] **Step 3: Запустить** `cd frontend && npm test -- --run src/components/TaskForm.test.tsx src/components/CreateTaskModal.test.tsx` — FAIL.
- [ ] **Step 4: Реализовать** по Interfaces; `App.tsx` передаёт `workspace` выбранной области (или `undefined` на «Все задачи») в `CreateTaskModal`.
- [ ] **Step 5: Запустить** `npm test -- --run` — PASS.
- [ ] **Step 6: Commit** `Create tasks in the selected workspace`.

---
### Task 13: Экран «Рабочие области»

**Files:**
- Create: `components/WorkspacesPage.tsx`, `components/WorkspaceForm.tsx`
- Modify: `App.tsx` (вид `'workspaces'`), `styles.css`
- Test: `WorkspacesPage.test.tsx`, `WorkspaceForm.test.tsx`

**Interfaces:**
- Consumes: `useWorkspaces`, `useSaveWorkspace`, `useDeleteWorkspace`, `ConfirmDialog`, `useToast`.
- Produces: `WorkspacesPage({ onBack })` — таблица (по умолчанию ★, код, название, описание, Manual, число задач), «Новая область», «✎» и «🗑» в строке, кнопка «← К доске»; `WorkspaceForm({ workspace?, busy, onSubmit, onCancel })` — модальное окно: код (редактируется только при создании, при изменении `disabled`), название, описание, «Владелец» (всегда `disabled`, пусто), чекбоксы «Manual по умолчанию» и «Область по умолчанию». Корзина `disabled` у области с задачами и у области по умолчанию; удаление с `ConfirmDialog`; ошибки API — в `Toast`.

- [ ] **Step 1: Тесты `WorkspaceForm.test.tsx`:** при создании код вводится и приводится к верхнему регистру, при изменении поле кода `disabled`; поле «Владелец» всегда `disabled`; без названия отправка заблокирована; код вне формата показывает ошибку и не отправляется.
- [ ] **Step 2: Тесты `WorkspacesPage.test.tsx`:** показывает строки и ★; создание вызывает `createWorkspace`; изменение вызывает `updateWorkspace` без `code`; корзина `disabled` у области с задачами и у области по умолчанию; удаление пустой области требует подтверждения; ошибка 409 показывается в уведомлении.
- [ ] **Step 3: Запустить** — FAIL. **Step 4: Реализовать** по макету (экраны 3–4 `docs/specification/uix/workspaces.html`). **Step 5:** `npm test -- --run && npm run build` — PASS.
- [ ] **Step 6: Commit** `Add workspaces management page`.

---

### Task 14: Запуск агента по области и финальная проверка

**Files:**
- Modify: `App.tsx`, `components/AgentRunButton` (метка), `components/Toast` (при необходимости), `README.md`, `docs/agent-guide.md` (раздел «Запуск агента из интерфейса»), `docs/symphony-roadmap.md` (этап 1 → сделано)
- Test: `App.test.tsx`

- [ ] **Step 1: Тесты `App.test.tsx`:** значок запуска в шапке на доске области вызывает `runAgents('TEAM')`, на «Все задачи» — `runAgents(undefined)`; уведомление «Запущено агентов: 3 из 8» (при `skippedByLimit > 0` с пометкой о лимите 10), «Нет задач для запуска» при `eligible = 0`, текст ошибки при отказе API; `aria-label` значка отражает область («Запустить агентов для задач области TEAM» / «…для всех задач»); во время запроса кнопка `disabled`.
- [ ] **Step 2: Реализовать;** обновить README (область, ключ, каталог задач, `app.agent.task-dir`), `docs/symphony-roadmap.md` — этап 1 «Сделано», добавить оговорку: workspace-каталог и хуки есть, `WORKFLOW.md` — этап 2.
- [ ] **Step 3: Полная проверка:** `./gradlew build` (PASS), `cd frontend && npm ci && npm test -- --run && npm run build` (PASS); вручную на `docker compose up -d postgres` + `./gradlew bootRun` + `npm run dev`: создать область `TEAM`, две задачи → `TEAM-1`, `TEAM-2`; назначить `TEAM` по умолчанию; перезагрузить страницу (открывается `TEAM`); запустить агента на задаче → каталог `workspaces/TEAM/TEAM-1`; перевести в Done → каталог удалён; `tools/list` MCP возвращает 12 инструментов.
- [ ] **Step 4: Commit** `Document workspaces and mark roadmap stage 1 done`.

---

## Self-Review

- **Покрытие спеки:** данные/миграции — Task 1; правила кода, номеров, области по умолчанию, удаления — Task 2–3; наследование Manual и `created_by_agent` — Task 4–5; MCP и ключи — Task 5; каталог, хуки, `directory_path`, prompt `{taskKey}` — Task 6–7; очистка — Task 8; UI (панель, шапка, карточка, управление, форма задачи, In Progress) — Task 10–13 (In Progress выполнено ранее); запуск по области — Task 7, 14; документация — Task 5, 14.
- **Согласованность имён:** `workspaceCode`/`workspaceId`, `createdByAgent`, `TaskKeyUtils.format/parse`, `TaskDirectoryService.pathFor/prepare/afterRun/remove`, `createTask(task, actor)` используются одинаково во всех задачах.
- **Допущение:** лимит `max-concurrent` мягкий (по данным БД без блокировки): при одновременных нажатиях на разных экземплярах возможно небольшое превышение; запуск одной задачи из карточки лимитом не блокируется.
