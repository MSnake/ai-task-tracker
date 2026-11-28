# WORKFLOW.md Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Читать политику агентов (промпт, хуки, таймауты, лимит) из `WORKFLOW.md` с горячей перезагрузкой.

**Architecture:** `WorkflowService` держит в `AtomicReference` последнюю рабочую неизменяемую `WorkflowConfig`, собранную из `AppProperties` (дефолты) + файла. Парсер `WorkflowParser` — чистая функция текст→конфиг. Потребители читают `workflowService.current()` вместо `AppProperties`.

**Tech Stack:** Java 21, Spring Boot 3.5, SnakeYAML (из Spring Boot), jmustache 1.16, JUnit 5, StepVerifier.

**Spec:** `docs/superpowers/specs/2026-11-28-workflow-md-design.md`

## Global Constraints
- Ключи front matter kebab-case: `default-agent`, `max-concurrent`, `idle-timeout`, `hook-timeout`, `hooks.{after-create,before-run,after-run,before-remove}`; неизвестный ключ — ошибка.
- Mustache: без HTML-экранирования, неизвестная переменная — ошибка; контекст `task.id`, `task.key`, `task.title`, `task.description`, `guidePath`.
- Путь файла `app.agent.workflow-file`, по умолчанию `WORKFLOW.md`.
- Нет файла — значения `application.yml`; невалидный при старте — запуск отклоняется; невалидный при перезагрузке — остаётся последняя рабочая.
- Блокирующий I/O только в `boundedElastic`; комментарии/логи на русском, `message` исключений на английском, `userMessage` на русском; DI через конструктор.

## Review Focus
- Файл с BOM и CRLF-переводами строк разбирается так же, как LF.
- Файл без закрывающего `---` / пустой / только front matter без тела — понятная ошибка либо шаблон по умолчанию.
- Название задачи или описание содержит `{{`, `<`, `&` — вставляются как есть, повторно не интерполируются.
- Файл переписан во время чтения (частичная запись) — не ломает последнюю рабочую версию.
- `idle-timeout: 0`/отрицательные значения и `max-concurrent: 0` — отклоняются с ошибкой валидации.

---

### Task 1: Модель и разбор файла

**Files:**
- Create: `src/main/java/com/tgu/tasktracker/service/workflow/WorkflowConfig.java`, `WorkflowParser.java`, `WorkflowException.java` (наследник `TrackerException`)
- Modify: `build.gradle` (блок «Шаблоны»: `implementation 'com.samskivert:jmustache:1.16'`)
- Test: `src/test/java/com/tgu/tasktracker/service/workflow/WorkflowParserTest.java`

**Interfaces:**
- Produces: `record WorkflowConfig(String defaultAgent, int maxConcurrent, Duration idleTimeout, Duration hookTimeout, AppProperties.Hooks hooks, String promptTemplate)`
- Produces: `static WorkflowConfig WorkflowParser.parse(String text, WorkflowConfig defaults)` — бросает `WorkflowException` (unchecked); шаблон компилируется при разборе (ошибка синтаксиса — сразу).
- Produces: `static String WorkflowParser.render(String template, Map<String,Object> context)` — strict Mustache.

- [ ] **Step 1: Failing-тесты** (`@Nested` по сценариям, `StepVerifier` не нужен): `testOkFullFile` (все ключи + тело → поля config, `hooks.afterCreate == List.of("git","clone","x",".")`), `testDefaultsWhenKeysAbsent` (пустой front matter → поля `defaults`), `testEmptyBodyKeepsDefaultTemplate`, `testNoFrontMatterTreatsAllAsBody`, `testUnknownKeyFails` (`foo: 1` → `WorkflowException`), `testBadDurationFails`, `testNonPositiveLimitsFail` (`max-concurrent: 0`, `idle-timeout: PT0S`), `testBomAndCrlf`, `testMissingClosingDelimiterFails`, `testRenderStrictUnknownVariableFails` (`{{task.nope}}`), `testRenderNoEscaping` (`task.title="<a> & {{x}}"` → выводится как есть).
- [ ] **Step 2: Запустить** `./gradlew test --tests "*WorkflowParserTest"` — FAIL (классов нет).
- [ ] **Step 3: Реализовать** `WorkflowConfig`, `WorkflowParser`, `WorkflowException`. YAML — `new Yaml(new SafeConstructor(new LoaderOptions()))`; длительности через `org.springframework.boot.convert.DurationStyle.detectAndParse`; Mustache — `Mustache.compiler().escapeHTML(false)`.
- [ ] **Step 4: Запустить тот же тест** — PASS.
- [ ] **Step 5: Commit** `Add WORKFLOW.md parser`.

### Task 2: WorkflowService (загрузка и перезагрузка)

**Files:**
- Create: `src/main/java/com/tgu/tasktracker/service/workflow/WorkflowService.java`
- Modify: `config/properties/AppProperties.java` (в `Agent`: `private String workflowFile = "WORKFLOW.md";`, Javadoc; `taskPrompt` переписать на Mustache `{{task.key}}`, `{{task.id}}`, `{{guidePath}}`), `application.yml` (`workflow-file`)
- Test: `src/test/java/com/tgu/tasktracker/service/workflow/WorkflowServiceTest.java` (временный каталог `@TempDir`)

**Interfaces:**
- Consumes: `WorkflowParser.parse`, `WorkflowConfig`.
- Produces: `WorkflowConfig current()` — делает дешёвую проверку mtime+size и при изменении перечитывает; при ошибке в режиме «нет рабочей версии» бросает `ImpossibleOperationException` (userMessage с причиной), иначе возвращает последнюю рабочую.
- Produces: `Optional<String> lastError()`; `String render(TaskEntity task)` — формирует контекст и вызывает `WorkflowParser.render`; `@Scheduled(fixedDelayString="${app.agent.watchdog-interval}")` `void reloadIfChanged()`; конструктор `WorkflowService(AppProperties properties)`.

- [ ] **Step 1: Failing-тесты:** `testNoFileUsesProperties` (`current()` = дефолты из properties), `testLoadsFile`, `testReloadOnChange` (изменить файл, сдвинуть mtime → новое значение), `testInvalidAtStartRejects` (бросает `ImpossibleOperationException`, `lastError()` непусто), `testInvalidOnReloadKeepsLastGood` (рабочая версия сохраняется, `lastError()` непусто), `testFileDeletedFallsBackToProperties`, `testRenderTaskFields` (ключ `TEAM-1`, UUID, title, description, `guidePath` — абсолютный путь из `agent.guidePath`).
- [ ] **Step 2: Запустить** `./gradlew test --tests "*WorkflowServiceTest"` — FAIL.
- [ ] **Step 3: Реализовать** сервис; чтение файла синхронное (малый файл), вызов из реактивных цепочек оборачивать в `boundedElastic` на стороне потребителей. Дефолты строятся из `AppProperties` при каждом `current()` (тесты меняют properties). `@EnableScheduling` уже включён в `config/SchedulingConfig`.
- [ ] **Step 4: Запустить тот же тест** — PASS.
- [ ] **Step 5: Commit** `Add WorkflowService with hot reload`.

### Task 3: Подключение потребителей

**Files:**
- Modify: `service/AgentLaunchService.java` (`launchForTask`: промпт = `workflowService.render(task)` внутри `fromCallable` на `boundedElastic`; `pickDefault` — `current().defaultAgent()`; `runBatch` — `current().maxConcurrent()`; удалить константы `TASK_PLACEHOLDER`, `KEY_PLACEHOLDER`, `GUIDE_PLACEHOLDER`), `service/TaskDirectoryService.java` (хуки и `hookTimeout` из `current()`), `service/AgentRunWatchdog.java` (`idleTimeout` из `current()`)
- Test: правки `AgentLaunchServiceTest`, `TaskDirectoryServiceTest`, `AgentRunWatchdogTest` (в конфигурации подставить настоящий `WorkflowService(properties)` — дефолты совпадают с прежним поведением, существующие проверки остаются зелёными)

**Interfaces:**
- Consumes: `WorkflowService.current()`, `render(TaskEntity)`.

- [ ] **Step 1: Failing-тест** в `AgentLaunchServiceTest`: `testPromptRenderedFromWorkflowFile` (файл с телом `Задача {{task.key}}` → в команде процесса аргумент `Задача TEAM-1`); `testInvalidWorkflowRejectsLaunch` (невалидный файл → `StepVerifier ... expectError(ImpossibleOperationException.class)`, запуск в `agent_run` не регистрируется); в `TaskDirectoryServiceTest` — `testHooksFromWorkflowFile`.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentLaunchServiceTest" --tests "*TaskDirectoryServiceTest"` — FAIL.
- [ ] **Step 3: Внести правки** в три сервиса; конструкторы получают `WorkflowService` (через `@RequiredArgsConstructor`), поправить тестовые контексты.
- [ ] **Step 4: Запустить** `./gradlew test` — все PASS.
- [ ] **Step 5: Commit** `Read agent policy from WORKFLOW.md`.

### Task 4: Файл по умолчанию и документация

**Files:**
- Create: `WORKFLOW.md` (корень; front matter повторяет текущие значения `application.yml`: `default-agent: pi`, `max-concurrent: 10`, `idle-timeout: PT30M`, `hook-timeout: PT5M`, пустые хуки закомментированы примером `git clone`; тело — текущий промпт в Mustache)
- Modify: `README.md` (раздел про `WORKFLOW.md`: формат, переменные шаблона, поведение при ошибке), `docs/symphony-roadmap.md` (таблица: «Политика в репозитории» → Сделано; этап 2 помечен выполненным; в разделе про перенос хуков этапа 1 убрать пометку «пока в application.yml»), `application.yml` (комментарий: переопределяется `WORKFLOW.md`)
- Test: `WorkflowParserTest#testRepositoryWorkflowFileIsValid` — разбирает корневой `WORKFLOW.md` без ошибок.

- [ ] **Step 1: Failing-тест** `testRepositoryWorkflowFileIsValid` (читает `Path.of("WORKFLOW.md")`).
- [ ] **Step 2: Запустить** `./gradlew test --tests "*WorkflowParserTest"` — FAIL (файла нет).
- [ ] **Step 3: Создать** `WORKFLOW.md`, обновить документы.
- [ ] **Step 4: Запустить** `./gradlew test` — PASS; вручную: запустить backend, изменить тело файла, запустить агента — в логе запуска новый промпт без перезапуска.
- [ ] **Step 5: Commit** `Add WORKFLOW.md and document it`.
