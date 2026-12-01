# Признаки жизни агента в логе (вызовы инструментов) — план реализации

> **Для агентов-исполнителей:** ОБЯЗАТЕЛЬНЫЙ SUB-SKILL: используйте superpowers:subagent-driven-development (рекомендуется) или superpowers:executing-plans. Шаги — чекбоксы (`- [ ]`).

**Цель:** в логе запуска `pi` видно вызовы инструментов по мере работы (не только финальный ответ), с временем, когда бэкенд
впервые увидел каждую строку; `AgentRunWatchdog` и человек видят, что файл лога меняется, пока агент реально работает.

**Архитектура:** профиль `pi` в `application.yml` переключается на `pi --mode json` и помечается `log-format: PI_JSON`.
`AgentProcessStarter` не меняется — пишет stdout в файл как раньше. Новый чистый разборщик `AgentLogRenderer` (без I/O,
без Spring) превращает построчный JSON-поток `pi` в читаемые строки (вызов инструмента или финальный текст), пропуская
нераспознанные/битые строки. Новый компонент `AgentLogLineTimestamps` — кэш «номер строки → когда её впервые увидели»
на активный запуск, чистится при завершении запуска. `AgentLogService.readTail` для профилей `PI_JSON` читает лог целиком
(файлы задачи не сотни МБ), прогоняет через разборщик и кэш времени, затем обрезает уже читаемый результат до `tailKb` той
же UTF-8-безопасной логикой, что и сейчас для `TEXT`. Остальные профили (`claude`, `codex`) не меняются.

**Стек:** Java 21, Jackson (`ObjectMapper`/`JsonNode`, уже в classpath через Spring WebFlux), JUnit 5, Mockito, reactor-test.

**Дизайн:** `docs/superpowers/specs/2026-12-01-agent-log-liveness-design.md`.

## Глобальные ограничения

- Время строки — момент первого наблюдения бэкендом, не время события (`pi` его не передаёт); локальное время сервера,
  формат `HH:mm:ss`. Повторное чтение той же строки не меняет её время.
- Показываем: `tool_execution_start` (имя инструмента + ключевой аргумент: `bash`→`command`, `edit`/`write`/`read`→`path`,
  иначе — только имя) и финальный/промежуточный текст ассистента (`message_end` с `message.role == "assistant"` и хотя бы
  одним элементом `content` типа `"text"`; элементы `"toolCall"` в том же событии не дублируются — они уже показаны через
  `tool_execution_start`). `tool_execution_update`/`tool_execution_end` отдельной строкой не показываются.
- Нераспознанные и синтаксически неверные строки (в том числе недописанная последняя строка активного запуска)
  пропускаются молча, не прерывая остальной вывод; на следующем опросе (polling) дописанная строка будет показана.
- `log-format` — новое поле профиля агента (`AppProperties.Profile`), по умолчанию `TEXT`; меняется только профиль `pi`
  (`log-format: PI_JSON`, команда `[pi, --mode, json, -p, "{prompt}"]`). `claude`/`codex`/`opencode` не трогаем.
  `WORKFLOW.md` этот параметр не затрагивает (свойство профиля агента, не политики задач).
  **Упрощение против буквального текста дизайна** (разрешено разделом «Остаётся исполнителю»): для `PI_JSON` лог читается
  целиком через `Files.readString`, а не тем же `RandomAccessFile`-срезом, что и `TEXT`; обрезка по границе JSON-строки в
  сырых байтах не нужна, потому что мы всегда парсим с начала файла и обрезаем уже готовый читаемый текст.
- Кэш времени (`AgentLogLineTimestamps`) — состояние только на активные запуски; запись для `runId` удаляется, когда
  `run.getActive() != true` (следующее чтение после завершения запуска).
- Код и тесты по `AGENTS.md`: без `block()`, DI через конструктор, логи на русском, `message` исключений на английском,
  `@DisplayName`, `@Nested`, `StepVerifier`. Сначала тест, увидеть падение.
- Ветка `feature/retry-reconcile` (продолжение текущей работы); коммиты `Add …` / `Fix …`.

## Review Focus

- Профиль `pi` удалили/переименовали из конфигурации после того, как запуск уже прошёл с `agentId=pi` — чтение лога не
  падает, просто отдаёт `TEXT` (Task 4).
- Строка `message_end` с `role: "user"`/`"system"`/`"toolResult"` не показывается как текст ассистента (Task 2).
- `message_end` с `role: "assistant"`, где все элементы `content` — `toolCall` без текста, не даёт пустую строку (Task 2).
- Файл лога ещё пуст (`Files.isRegularFile` ложно или нулевой размер) — пустая строка, не ошибка (Task 4, уже покрыто
  существующим тестом `testMissingFile`, перепроверяется и для `PI_JSON`).
- Повторное чтение после завершения запуска (run неактивен) не держит кэш времени вечно — запись удаляется (Task 3, 4).
- Два разных запуска с одинаковыми номерами строк не путают время друг друга (Task 3).
- `tailKb`-обрезка читаемого текста для `PI_JSON` не начинается с «битого» UTF-8 символа — тот же код, что и для `TEXT`
  (Task 4, переиспользование `decodeTail`).

---

### Task 1: `log-format` в профиле агента, переключение `pi` на `--mode json`

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/config/properties/AppProperties.java`
- Modify: `src/main/resources/application.yml`
- Test: `src/test/java/com/tgu/tasktracker/config/properties/AppPropertiesTest.java` (создать, если файла нет — проверить
  существование перед написанием; если уже есть тесты `AppProperties`, добавить туда)

**Interfaces:**
- Produces: `AppProperties.Profile.logFormat` (`AppProperties.LogFormat`, `@Getter/@Setter`, по умолчанию `TEXT`).
- Produces: `enum AppProperties.LogFormat { TEXT, PI_JSON }`.

- [ ] **Step 1: Тест** на дефолт: новый `AppProperties.Profile()` (пустой конструктор) имеет `getLogFormat() == LogFormat.TEXT`.
      Если в проекте нет `AppPropertiesTest`, добавить маленький тест-класс с этим одним случаем (`@DisplayName("Класс
      AppProperties")`, `@Nested` «Профиль агента»); если тестов на `application.yml`-биндинг профилей ещё нет, этот шаг
      ограничивается тестом дефолтного значения enum — биндинг `log-format: PI_JSON` для `pi` проверяется позже через
      `AgentLogServiceTest` (Task 4), отдельный интеграционный тест на YAML-биндинг не нужен.
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AppPropertiesTest"` (или аналог) — FAIL (класс/геттер не существует).
- [ ] **Step 3: Реализовать.** В `AppProperties` (рядом с `enum ModelsFormat`) добавить:
      ```java
      /** Формат журнала вывода агента: как показывать лог запуска. */
      public enum LogFormat {
          /** Текст как есть (по умолчанию). */
          TEXT,
          /** Построчный JSON-поток {@code pi --mode json}: показываются вызовы инструментов и текст ассистента. */
          PI_JSON
      }
      ```
      В `Profile` — поле `private LogFormat logFormat = LogFormat.TEXT;` с Javadoc. В `application.yml` для профиля `pi`:
      `command: [pi, --mode, json, -p, "{prompt}"]` и `log-format: PI_JSON`; добавить комментарий на русском, зачем режим
      `json` (признаки жизни в логе). Профили `opencode`/`claude`/`codex` не трогать.
- [ ] **Step 4: Запустить** тот же тест — PASS; затем `./gradlew test` целиком (профиль `pi` используется в
      `AgentLaunchServiceTest` — проверить, что ни один тест не завязан на точный список аргументов команды `pi` в
      `application.yml`; если завязан — поправить ожидание в этом же шаге, это не меняет поведения, только конфигурацию).
- [ ] **Step 5: Commit** `Add log-format profile field and switch pi to --mode json`.

---

### Task 2: `AgentLogRenderer` — разбор JSON-потока в читаемые строки

**Files:**
- Create: `src/main/java/com/tgu/tasktracker/utils/AgentLogRenderer.java`
- Test: `src/test/java/com/tgu/tasktracker/utils/AgentLogRendererTest.java`

**Interfaces:**
- Produces: `record AgentLogRenderer.RenderedEntry(int lineIndex, String text)` — `lineIndex` считается от 0 по позиции
  строки в исходном тексте (`split("\n", -1)`, включая пустые строки — иначе индексы «поплывут» при росте файла; пустая
  строка просто не парсится как JSON и пропускается, но съедает свой индекс).
- Produces: `static List<RenderedEntry> AgentLogRenderer.render(String rawJsonLines)`.

- [ ] **Step 1: Тесты** (`@Nested` по сценариям; сырые строки — реальная форма событий `pi --mode json`, проверенная вручную):
  ```java
  @Test
  @DisplayName("tool_execution_start: bash показывает команду")
  void testBashToolCall() {
      String raw = "{\"type\":\"tool_execution_start\",\"toolCallId\":\"t1\",\"toolName\":\"bash\","
              + "\"args\":{\"command\":\"ls -la\"}}";
      assertEquals(List.of(new AgentLogRenderer.RenderedEntry(0, "→ bash: ls -la")), AgentLogRenderer.render(raw));
  }

  @Test
  @DisplayName("tool_execution_start: edit и write показывают путь, read — путь, неизвестный тул — только имя")
  void testOtherToolCalls() {
      String raw = String.join("\n",
              "{\"type\":\"tool_execution_start\",\"toolName\":\"edit\",\"args\":{\"path\":\"src/Foo.java\"}}",
              "{\"type\":\"tool_execution_start\",\"toolName\":\"write\",\"args\":{\"path\":\"README.md\"}}",
              "{\"type\":\"tool_execution_start\",\"toolName\":\"read\",\"args\":{\"path\":\"pom.xml\"}}",
              "{\"type\":\"tool_execution_start\",\"toolName\":\"mcp__tracker__get_task\",\"args\":{\"taskId\":\"1\"}}");
      assertEquals(List.of(
              new AgentLogRenderer.RenderedEntry(0, "→ edit: src/Foo.java"),
              new AgentLogRenderer.RenderedEntry(1, "→ write: README.md"),
              new AgentLogRenderer.RenderedEntry(2, "→ read: pom.xml"),
              new AgentLogRenderer.RenderedEntry(3, "→ mcp__tracker__get_task")), AgentLogRenderer.render(raw));
  }

  @Test
  @DisplayName("message_end ассистента с текстом показывается; toolCall в том же событии не дублируется")
  void testAssistantTextMessage() {
      String raw = "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
              + "[{\"type\":\"toolCall\",\"name\":\"bash\",\"arguments\":{\"command\":\"ls\"}}]}}\n"
              + "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
              + "[{\"type\":\"text\",\"text\":\"Готово.\"}]}}";
      assertEquals(List.of(new AgentLogRenderer.RenderedEntry(1, "Готово.")), AgentLogRenderer.render(raw));
  }

  @Test
  @DisplayName("message_end не-ассистента (user/system/toolResult) пропускается")
  void testNonAssistantMessagesSkipped() {
      String raw = String.join("\n",
              "{\"type\":\"message_end\",\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"привет\"}]}}",
              "{\"type\":\"message_end\",\"message\":{\"role\":\"system\",\"content\":\"\"}}",
              "{\"type\":\"message_end\",\"message\":{\"role\":\"toolResult\",\"content\":[{\"type\":\"text\",\"text\":\"ok\"}]}}");
      assertTrue(AgentLogRenderer.render(raw).isEmpty());
  }

  @Test
  @DisplayName("tool_execution_update/_end, неизвестный type, битая и пустая строка пропускаются без ошибки")
  void testSkipsNoiseAndInvalidLines() {
      String raw = String.join("\n",
              "{\"type\":\"session\",\"version\":3}",
              "{\"type\":\"tool_execution_update\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
              "{\"type\":\"tool_execution_end\",\"toolName\":\"bash\",\"result\":{}}",
              "не json вообще",
              "",
              "{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"pwd\"",
              "{\"type\":\"turn_end\"}");
      assertTrue(AgentLogRenderer.render(raw).isEmpty());
  }

  @Test
  @DisplayName("Многострочный текст ассистента остаётся одной записью с переносами строк внутри")
  void testMultilineAssistantText() {
      String raw = "{\"type\":\"message_end\",\"message\":{\"role\":\"assistant\",\"content\":"
              + "[{\"type\":\"text\",\"text\":\"Строка 1\\nСтрока 2\"}]}}";
      assertEquals(List.of(new AgentLogRenderer.RenderedEntry(0, "Строка 1\nСтрока 2")), AgentLogRenderer.render(raw));
  }
  ```
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentLogRendererTest"` — FAIL (класс не существует).
- [ ] **Step 3: Реализовать** `AgentLogRenderer` (`@NoArgsConstructor(access = AccessLevel.PRIVATE)`, статические методы,
      внутренний `private static final ObjectMapper MAPPER = new ObjectMapper();`). Алгоритм: `rawJsonLines.split("\n", -1)`,
      для каждой строки с индексом `i` — `try { JsonNode node = MAPPER.readTree(line); } catch (Exception e) { continue; }`;
      пустая/`null`/не-объект `node` — пропустить; `type` не `"tool_execution_start"` и не `"message_end"` — пропустить;
      для `tool_execution_start` — собрать `"→ " + toolName + argSuffix(toolName, node.path("args"))`; для `message_end` —
      проверить `node.path("message").path("role").asText()`, если не `"assistant"` — пропустить; собрать текст из
      `content` (если это массив — конкатенация `text` полей элементов с `type=="text"` через `"\n"`; если после сборки
      пусто — пропустить, запись не добавляется). `argSuffix`: `bash`→`": " + args.path("command").asText()`;
      `edit`/`write`/`read`→`": " + args.path("path").asText()`; иначе — `""`; если ожидаемое поле отсутствует/не текст —
      тоже `""` (не падать).
- [ ] **Step 4: Запустить** тот же тест — PASS.
- [ ] **Step 5: Commit** `Add AgentLogRenderer for pi JSON log stream`.

---

### Task 3: `AgentLogLineTimestamps` — кэш времени первого наблюдения

**Files:**
- Create: `src/main/java/com/tgu/tasktracker/config/ClockConfig.java`
- Create: `src/main/java/com/tgu/tasktracker/service/AgentLogLineTimestamps.java`
- Test: `src/test/java/com/tgu/tasktracker/service/AgentLogLineTimestampsTest.java`

**Interfaces:**
- Produces: бин `Clock` (`Clock.systemDefaultZone()`) в `ClockConfig` (`@Configuration`).
- Produces: `AgentLogLineTimestamps` (`@Component`, `@RequiredArgsConstructor`, поле `private final Clock clock`):
  `public Instant firstSeen(UUID runId, int lineIndex)` и `public void evict(UUID runId)`.

- [ ] **Step 1: Тесты:**
  ```java
  @DisplayName("Класс AgentLogLineTimestamps")
  class AgentLogLineTimestampsTest {

      private final Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
      private final Instant t2 = Instant.parse("2026-12-01T10:00:05Z");
      private final Clock clock = mock(Clock.class);
      private final AgentLogLineTimestamps timestamps = new AgentLogLineTimestamps(clock);

      @Test
      @DisplayName("Время строки фиксируется при первом обращении и не меняется при повторных")
      void testStableAcrossCalls() {
          when(clock.instant()).thenReturn(t1);
          assertEquals(t1, timestamps.firstSeen(RUN_ID, 3));

          when(clock.instant()).thenReturn(t2);
          assertEquals(t1, timestamps.firstSeen(RUN_ID, 3));
      }

      @Test
      @DisplayName("Разные строки одного запуска и запуски не пересекаются")
      void testDoesNotMixLinesOrRuns() {
          UUID other = UUID.randomUUID();
          when(clock.instant()).thenReturn(t1);
          timestamps.firstSeen(RUN_ID, 0);
          when(clock.instant()).thenReturn(t2);

          assertEquals(t2, timestamps.firstSeen(RUN_ID, 1));
          assertEquals(t2, timestamps.firstSeen(other, 0));
      }

      @Test
      @DisplayName("evict убирает запуск: следующее обращение фиксирует новое время")
      void testEvictForgetsRun() {
          when(clock.instant()).thenReturn(t1);
          timestamps.firstSeen(RUN_ID, 0);

          timestamps.evict(RUN_ID);
          when(clock.instant()).thenReturn(t2);

          assertEquals(t2, timestamps.firstSeen(RUN_ID, 0));
      }
  }
  ```
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentLogLineTimestampsTest"` — FAIL (классы не существуют).
- [ ] **Step 3: Реализовать.** `ClockConfig`: один `@Bean public Clock clock() { return Clock.systemDefaultZone(); }`.
      `AgentLogLineTimestamps`: `private final Map<UUID, Map<Integer, Instant>> seen = new ConcurrentHashMap<>();`;
      `firstSeen` — `seen.computeIfAbsent(runId, id -> new ConcurrentHashMap<>()).computeIfAbsent(lineIndex, i ->
      clock.instant())`; `evict` — `seen.remove(runId)`.
- [ ] **Step 4: Запустить** тот же тест — PASS.
- [ ] **Step 5: Commit** `Add AgentLogLineTimestamps cache and Clock bean`.

---

### Task 4: `AgentLogService` — подключить формат `PI_JSON`

**Files:**
- Modify: `src/main/java/com/tgu/tasktracker/service/AgentLogService.java`
- Test: `src/test/java/com/tgu/tasktracker/service/AgentLogServiceTest.java`

**Interfaces:**
- Consumes: `AgentLogRenderer.render(String)`, `AgentLogRenderer.RenderedEntry` (Task 2); `AgentLogLineTimestamps.firstSeen`/
  `.evict` (Task 3); `AppProperties.Profile.logFormat`, `AppProperties.LogFormat` (Task 1).
- Produces: не меняет публичную сигнатуру `readTail(UUID runId, Integer tailKb)`.

- [ ] **Step 1: Тесты** (добавить в существующий `AgentLogServiceTest`; конструктор сервиса получит новый параметр —
      поправить `setUp()` и объявление поля `timestamps`/`clock`):
  ```java
  private final Clock clock = mock(Clock.class);
  private AgentLogLineTimestamps timestamps;
  // в setUp(): timestamps = new AgentLogLineTimestamps(clock);
  //            service = new AgentLogService(runService, properties, timestamps);

  private void logForAgent(String content, String agentId, boolean active) throws IOException {
      // как logFor(content), но run.setAgentId(agentId) и run.setActive(active) перед when(runService.getById(...))
  }

  @Test
  @DisplayName("Профиль PI_JSON: лог превращается в читаемые строки со временем первого наблюдения")
  void testPiJsonFormatRendersReadableLines() throws IOException {
      properties.getAgent().getProfiles().add(new AppProperties.Profile("pi-json-test", "x",
              List.of("pi")) {{ setLogFormat(AppProperties.LogFormat.PI_JSON); }});
      // (или настроить logFormat через сеттер на существующем профиле "pi" из дефолтных properties, если он там уже есть —
      //  предпочтительно, чтобы не плодить профиль; исполнитель выбирает путь, не меняющий остальные тесты)
      logForAgent("{\"type\":\"tool_execution_start\",\"toolName\":\"bash\",\"args\":{\"command\":\"ls\"}}",
              "pi-json-test", true);
      Instant now = Instant.parse("2026-12-01T10:00:00Z");
      when(clock.instant()).thenReturn(now);

      StepVerifier.create(service.readTail(RUN_ID, 10))
              .expectNext("[10:00:00] → bash: ls\n") // точный формат времени — решает исполнитель; тест подогнать под
                                                       // реализацию (локальная зона теста, см. Step 3 ниже)
              .verifyComplete();
  }

  @Test
  @DisplayName("Повторное чтение не меняет время уже показанной строки")
  void testPiJsonTimeIsStableBetweenReads() throws IOException { /* два вызова readTail с разным clock.instant(),
      проверка, что время в выводе одинаковое */ }

  @Test
  @DisplayName("Профиль TEXT или отсутствующий агент — лог отдаётся как есть, без разбора")
  void testUnknownOrTextProfileKeepsRawLog() throws IOException {
      logForAgent("{\"type\":\"tool_execution_start\"}", "no-such-agent", true);

      StepVerifier.create(service.readTail(RUN_ID, 10))
              .expectNext("{\"type\":\"tool_execution_start\"}")
              .verifyComplete();
  }

  @Test
  @DisplayName("Завершённый запуск PI_JSON: кэш времени для него освобождается")
  void testPiJsonEvictsTimestampsWhenRunFinished() throws IOException {
      // активный запуск -> readTail фиксирует время t1 для строки; затем run.active=false, другое clock.instant()=t2,
      // новый readTail -> вызвать timestamps напрямую после: assertThrows/проверить, что для нового запуска с тем же
      // номером строки время снова t2 (т.е. evict случился) — через публичный API timestamps, доступный в тесте
  }
  ```
  Существующие тесты (`testWholeFile`, `testTailCutOnCharacterBoundary`, `testDefaultTail`, `testMissingFile`,
  `testInvalidTail`) не меняют ожидания — только конструктор `AgentLogService` в `setUp()` получает новый параметр;
  профиль по умолчанию для `createTestRun` (`TestHelper`) должен резолвиться в `TEXT` (не ломает их).
- [ ] **Step 2: Запустить** `./gradlew test --tests "*AgentLogServiceTest"` — FAIL (новый конструктор, новое поведение).
- [ ] **Step 3: Реализовать.**
  - Конструктор `AgentLogService(AgentRunEntityService runService, AppProperties properties,
    AgentLogLineTimestamps timestamps)`.
  - `private AppProperties.LogFormat formatFor(String agentId)`: `properties.getAgent().getProfiles().stream()
    .filter(p -> Objects.equals(p.getId(), agentId)).findFirst().map(AppProperties.Profile::getLogFormat)
    .orElse(AppProperties.LogFormat.TEXT)`.
  - Извлечь из текущего `readTail(Path, int)` общую часть обрезки в `private static String decodeTail(byte[] bytes,
    boolean fromStart)` (копия существующей логики пропуска «хвоста» многобайтового символа, без `start>0`, а параметром
    `fromStart`). `readTail(Path, int)` вызывает `decodeTail(bytes, start == 0)`.
  - Новый `private static String trimToTailBytes(String text, int maxBytes)`: `byte[] all = text.getBytes(UTF_8); int
    start = Math.max(0, all.length - maxBytes); return decodeTail(Arrays.copyOfRange(all, start, all.length), start == 0);`.
  - В основном потоке `readTail(UUID, Integer)`: после `runService.getById(run)` ветвление по
    `formatFor(run.getAgentId())`: `TEXT` — текущий путь (`readTail(Path.of(run.getLogFile()), kb*1024)`); `PI_JSON` —
    новый `renderPiJson(run, kb*1024)`.
  - `renderPiJson(AgentRunEntity run, int maxBytes)`: если `!Files.isRegularFile(Path.of(run.getLogFile()))` вернуть `""`;
    иначе `String raw = Files.readString(path, UTF_8)`; `List<RenderedEntry> entries = AgentLogRenderer.render(raw)`;
    собрать `StringBuilder`, на каждую запись — `DateTimeFormatter.ofPattern("HH:mm:ss").format(LocalTime.from(
    timestamps.firstSeen(run.getId(), entry.lineIndex()).atZone(ZoneId.systemDefault())))` (или эквивалент через
    `Instant`→`ZonedDateTime`), `"[" + time + "] " + entry.text() + "\n"`; после сборки — если
    `!Boolean.TRUE.equals(run.getActive())` вызвать `timestamps.evict(run.getId())`; вернуть
    `trimToTailBytes(sb.toString(), maxBytes)`.
- [ ] **Step 4: Запустить** `./gradlew test --tests "*AgentLogServiceTest"`, подогнать точный ожидаемый текст во временных
      тестах из Step 1 под реальный вывод форматтера (зависит от часового пояса машины — если это создаёт нестабильность
      теста, заменить точное сравнение строки на регулярное выражение вида `^\[\d{2}:\d{2}:\d{2}\] → bash: ls\n$`) — PASS.
- [ ] **Step 5: Запустить** `./gradlew test` целиком — PASS (регрессия по существующим TEXT-тестам и остальному проекту).
- [ ] **Step 6: Commit** `Render pi JSON log stream into readable lines with timestamps`.

---

### Task 5: Документация

**Files:**
- Modify: `README.md` (раздел про запуски агентов/лог)
- Modify: `docs/agent-guide.md` (если там упоминается лог)
- Modify: `docs/specification/ai-task-tracker-spec.md` (п. 34/35 и список технических деталей; раздел «Отложено: вывод
  размышлений агента в логе» — дополнить, что вызовы инструментов и текст теперь показываются без ожидания провайдера)
- Modify: `docs/superpowers/specs/2026-12-01-agent-log-liveness-design.md` (пометить как реализовано, зафиксировать
  принятое упрощение из Global Constraints этого плана)

- [ ] **Step 1:** В `README.md` описать: профиль `pi` запускается с `--mode json`, в логе видно вызовы инструментов
      (`→ bash: …`) и текст ассистента со временем первого наблюдения бэкендом (не точное время события); `log-format`
      профиля, как включить для другого агента при появлении похожего режима.
- [ ] **Step 2:** В `docs/specification/ai-task-tracker-spec.md` добавить предложение в п. 34 (или новый пункт) про
      `log-format`/`AgentLogRenderer`/`AgentLogLineTimestamps`, и дополнить раздел «Отложено: вывод размышлений агента в
      логе» строкой, что вызовы инструментов и текст ответа реализованы отдельно от размышлений (ссылка на дизайн
      `2026-12-01-agent-log-liveness-design.md`).
- [ ] **Step 3:** В дизайн-документе добавить короткую пометку «Реализовано: см. план `2026-12-01-agent-log-liveness.md`»
      и зафиксировать принятое упрощение (чтение файла целиком для `PI_JSON` вместо среза по байтам).
- [ ] **Step 4:** `./gradlew test` и (если фронтенд не менялся — проверить, что это так) `npm --prefix frontend test --
      --run` — PASS.
- [ ] **Step 5: Commit** `Document pi JSON log mode and tool-call liveness`.
