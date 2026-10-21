---
title: Разработать веб-приложение «Инженерный калькулятор»
status: ready
priority: Medium
estimate: L
created: 2026-10-21
---

# Разработать веб-приложение «Инженерный калькулятор»

## Контекст / Проблема
Нужен веб-калькулятор с инженерными функциями. Вычисления выполняются на сервере (Java), интерфейс на ванильном JS. Пользователю важны мгновенный отклик и история вычислений в рамках его сессии. Проект создаётся с нуля по правилам `~/.pi/agent/APPEND_SYSTEM.md` (реактивный стек WebFlux + R2DBC, Liquibase, Lombok, MapStruct). Если в рабочей копии есть черновой каркас на Spring MVC/JPA (`spring-boot-starter-web`, `data-jpa`, YAML-changelog) — он не соответствует этой задаче: удалить и начать заново.

## Цель
Пользователь открывает страницу, вводит выражение кнопками или с клавиатуры, получает результат с p95 ≤ 30 мс на стороне API и видит историю своих вычислений за текущую сессию.

## Scope
**Входит:**
- Бэкенд: Java 21, Spring Boot 3.5.x, Spring WebFlux, Spring Data R2DBC (PostgreSQL), Liquibase (XML, через JDBC-драйвер), Gradle (Groovy DSL).
- Фронтенд: ванильные HTML/CSS/JS, раздаётся приложением из `src/main/resources/static/`.
- Вычисление выражений на бэкенде (собственные токенайзер, парсер, вычислитель; без `eval`/скриптовых движков).
- Экранная клавиатура + ввод с физической клавиатуры в текстовое поле.
- Переключатель DEG/RAD (по умолчанию DEG).
- История вычислений в рамках анонимной сессии (без логина).
- OpenAPI-описание API (springdoc-openapi webflux-ui).

**Не входит:**
- Регистрация, логин, Spring Security.
- Docker / docker-compose / Testcontainers (PostgreSQL установлен локально).
- Комплексные числа, матрицы, символьная алгебра, построение графиков.
- SPA-фреймворки (React/Vue), мобильное приложение.
- Вычисления на клиенте.
- Spring MVC, Spring Data JPA/Hibernate, генерация схемы через ORM.

## Требования
1. **Операции:** `+ − × ÷`, унарный минус, скобки, проценты (`%`), степень (`^`), `sqrt`, `root(x, n)`, факториал `!`, `abs`, `mod`.
2. **Функции:** `sin, cos, tan, asin, acos, atan`, `sinh, cosh, tanh`, `ln`, `log` (десятичный), `log2`, `exp`, `floor`, `ceil`, `round`.
3. **Константы:** `pi`, `e`.
4. **Единицы угла:** DEG/RAD применяются к `sin, cos, tan, asin, acos, atan`; по умолчанию DEG; передаётся в запросе полем `angleUnit`.
5. **Точность:** вычисления в `double`, результат округляется до 12 значащих цифр, без хвостовых нулей; `sin(180)` в DEG возвращает `0`, а не `1.2e-16`.
6. **Приоритеты:** стандартные; `^` правоассоциативна; унарный минус ниже `^` (`-2^2 = -4`); `%` — постфиксный оператор «делить на 100».
7. **API** (префикс `/api/v1/<ресурс-в-единственном-числе>`, возвращают `Mono`/`Flux`):
   - `POST /api/v1/calculation` — тело `{ "expression": "sin(30)+2^3", "angleUnit": "DEG" }`, ответ `200 { "result": "8.5", "expression": "sin(30)+2^3", "angleUnit": "DEG" }`.
   - `GET /api/v1/history?limit=50` — последние записи текущей сессии от новых к старым; `limit` по умолчанию и максимум = 50.
   - `DELETE /api/v1/history` — очистка истории текущей сессии, ответ `204`.
   - Ошибка вычисления/валидации: `400 { "error": "<код>", "message": "<текст на русском>" }`, коды: `DIVISION_BY_ZERO`, `DOMAIN_ERROR`, `SYNTAX_ERROR`, `INVALID_INPUT`.
8. **Сессия:** идентификатор анонимной сессии (UUID) генерирует сервер в `WebFilter`, хранится в cookie `CALC_SESSION` (HttpOnly, SameSite=Lax, Path=/); значение кладётся в Reactor Context (ключ — константа в `ContextUtil`), `ThreadLocal` не используется. Невалидная/отсутствующая cookie → выдаётся новая. История изолирована между сессиями.
9. **История:** таблица `calculation_history` в PostgreSQL; хранится и отдаётся не более 50 последних записей на сессию (старые удаляются). В историю попадают только успешные вычисления.
10. **Производительность:** p95 времени ответа `POST /api/v1/calculation` ≤ 30 мс (замер на сервере, без сети) при 50 RPS. Запись в историю выполняется **асинхронно** после формирования ответа (отдельная неблокирующая подписка, ошибка записи логируется и не влияет на ответ). Вычисление не обращается к БД.
11. **Схема БД** создаётся только через Liquibase XML; ORM-генерация схемы запрещена. Применённые changeSet не правятся.
12. **UI:** кнопки цифр и операций, функции, `C`/`⌫`/`=`, переключатель DEG/RAD, поле ввода с поддержкой клавиатуры (Enter = вычислить, Esc = очистить), панель истории (клик по записи подставляет выражение), кнопка «Очистить историю». Ошибки показываются под полем ввода.
13. **Валидация:** длина выражения ≤ 500 символов; глубина вложенности ≤ 100; пустое выражение → `400 INVALID_INPUT`. Лимиты — в `@ConfigurationProperties` (`app.calculator.*`).
14. **Нефункциональные:** никаких `block()`/`Thread.sleep` в цепочках; запись истории и обрезка — под `@Transactional`/`TransactionalOperator`; комментарии, Javadoc, логи и пользовательские сообщения — на русском.

## Критерии приёмки
- Given `2+3*4`, When `POST /api/v1/calculation`, Then `result = "14"`.
- Given `sin(30)`, DEG, Then `"0.5"`; Given `sin(180)`, DEG, Then `"0"`.
- Given `sin(pi/2)`, RAD, Then `"1"`.
- Given `-2^2`, Then `-4`; Given `2^3^2`, Then `512`.
- Given `5!`, Then `120`; Given `sqrt(16)+root(27,3)`, Then `7`.
- Given `200*10%`, Then `20`.
- Given `1/0`, Then `400`, `error = "DIVISION_BY_ZERO"`.
- Given `sqrt(-1)`, `ln(0)`, `asin(2)`, `(-1)!`, `2.5!`, Then `400`, `error = "DOMAIN_ERROR"`.
- Given `2+*3` или незакрытая скобка, Then `400`, `error = "SYNTAX_ERROR"`.
- Given выражение длиннее 500 символов, глубина скобок > 100 или пустое выражение, Then `400`, `error = "INVALID_INPUT"`.
- Given первый запрос без cookie, Then в ответе `Set-Cookie: CALC_SESSION=<uuid>; HttpOnly; SameSite=Lax`.
- Given две разные сессии, When обе делают вычисления, Then `GET /api/v1/history` каждой возвращает только её записи.
- Given 55 успешных вычислений в одной сессии, Then в истории ровно 50 последних, порядок от новых к старым.
- Given неуспешное вычисление, Then запись в историю не добавляется.
- Given `DELETE /api/v1/history`, Then история текущей сессии пуста, чужие не затронуты.
- Given нагрузка 50 RPS, Then p95 `POST /api/v1/calculation` ≤ 30 мс (без первых 200 запросов прогрева).
- Given пользователь вводит `2+2` с физической клавиатуры и жмёт Enter, Then на экране `4` и запись появляется в истории.
- Given перезапуск приложения при той же cookie, Then история сессии сохраняется.

## Технические детали
Корневой пакет `com.example.calculator`. Слои — сверху вниз, без обратных зависимостей.

**Сборка (`build.gradle`, зависимости в сгруппированных блоках с комментариями):**
- Spring Boot: `spring-boot-starter-webflux`, `spring-boot-starter-data-r2dbc`, `spring-boot-starter-validation`.
- БД: `org.postgresql:r2dbc-postgresql` (runtime), `org.postgresql:postgresql` (JDBC, только для Liquibase), `org.liquibase:liquibase-core`.
- Утилиты: Lombok (`compileOnly` + `annotationProcessor`), MapStruct 1.5.x (+ processor, `lombok-mapstruct-binding`), `springdoc-openapi-starter-webflux-ui`.
- Тесты: `spring-boot-starter-test`, `reactor-test`.
- Java 21 toolchain, `options.release = 21`, UTF-8, Gradle Wrapper.

**Слои:**
- `controller/` — `CalculationController` (`/api/v1/calculation`), `HistoryController` (`/api/v1/history`): `@RestController`, `@RequiredArgsConstructor`, только приём → маппинг DTO → вызов сервиса → маппинг в Response DTO. Sessionid берётся из Reactor Context, цепочки начинаются с `Mono.deferContextual(Mono::just)`.
- `service/` — `CalculationService` (валидация → вычисление → фоновая запись истории), `service/entity/CalculationHistoryEntityService extends BaseEntityService<CalculationHistoryEntity, UUID>` (+ `findLastBySessionId`, `deleteBySessionId`, `saveAndTrim` в одной транзакции).
- `service/calculator/` — `parser` (токенайзер + рекурсивный спуск), `evaluator`, `function` (реестр функций и констант), форматтер результата (12 значащих цифр). Чистая логика без Spring-зависимостей и обращений к БД; ошибки — через иерархию исключений.
- `dao/model/entity/` — `BaseEntity` (UUID `id`, `create_time`, `create_user`, `last_modify_time`, `last_modify_user`; аудит — `AuditingEntityCallback`), `CalculationHistoryEntity` (`session_id`, `expression`, `result`, `angle_unit`); `@Getter @Setter @SuperBuilder @NoArgsConstructor @AllArgsConstructor @Table("calculation_history")`, поля с `@Column` и Javadoc `Поле БД - <имя>`. Время истории = `create_time`.
- `dao/model/type/AngleUnit` (`DEG`, `RAD`) + `dao/converter/AngleUnitToStringConverter` / `StringToAngleUnitConverter`, регистрация в `config/database/DatabaseConfig.r2dbcCustomConversions` (там же converters `Instant` ↔ `bigint`).
- `dao/repository/CalculationHistoryR2dbcRepository extends R2dbcRepository<CalculationHistoryEntity, UUID>` (`@Repository`; derived/`@Query`: последние N по сессии, удаление по сессии, удаление всего сверх 50 последних).
- `mapper/entity/CalculationHistoryEntityMapper extends BaseEntityMapper<CalculationHistoryEntity>` (`@Mapper(componentModel = "spring", unmappedTargetPolicy = IGNORE)`; `requestDtoToEntity`, `entityToResponseDto`, `patchEntityFromEntity`).
- `model/request/CalculationRequestDto` (`implements RequestEntity`), `model/response/CalculationResponseDto`, `HistoryItemResponseDto` (`implements ResponseEntity`, `@SuperBuilder`); все классы и поля — с `@Schema`.
- `model/exception/ErrorResponseDto` (`error`, `message`).
- `exception/` — база `CalculatorException` (`message` — английский для логов, `userMessage` — русский) и наследники: `ValidationException` (`INVALID_INPUT`, `SYNTAX_ERROR`), `ImpossibleOperationException` (`DIVISION_BY_ZERO`, `DOMAIN_ERROR`), при необходимости `BadRequestException`/`NotFoundException`; в исключении хранится код ошибки. `exception/handler/GlobalExceptionHandler` — единственное место маппинга в HTTP (4xx — `warn`/`debug`, 5xx — `error` со стек-трейсом); нераспознанные ошибки → `500` без утечки деталей.
- `utils/validator/ExpressionValidator implements DefaultPayloadValidator<CalculationRequestDto>` (`@Component`): пусто, длина, глубина скобок.
- `utils/ContextUtil` (ключи `sessionId`, `requestId`), `utils/RequestHeaderUtils` (разбор заголовков/cookie из `MultiValueMap`).
- `config/` — `ReactiveContextFilter` (`WebFilter`: выдача/чтение `CALC_SESSION`, запись в Reactor Context), `config/database/DatabaseConfig`, `config/properties/AppProperties` (`app.history.max-per-session=50`, `app.calculator.max-expression-length=500`, `app.calculator.max-depth=100`), `config/openapi`.

**БД (Liquibase XML):**
- `src/main/resources/db/changelog/changelog-master.xml`, `db/changelog/init/changelog-1.0-create_table-calculation_history.xml`.
- Один changeSet, `id` = имя файла, `<comment>`, `remarks` на каждой колонке, `<rollback>`. Колонки: `id uuid` (PK), `session_id uuid not null`, `expression varchar(500) not null`, `result varchar(64) not null`, `angle_unit varchar(3) not null`, `create_time bigint` (default `${now}`), `create_user`, `last_modify_time`, `last_modify_user` — как в `BaseEntity`.
- Индекс `(session_id, create_time DESC)`.

**Конфигурация (`application.yml`):** R2DBC-URL, JDBC-URL (для Liquibase), пользователь и пароль — из переменных окружения `DB_R2DBC_URL`, `DB_JDBC_URL`, `DB_USER`, `DB_PASSWORD` (значения по умолчанию — только URL `localhost` и БД `calculator`, без пароля). Для тестов — профиль `test` (`application-test.yml`, БД `calculator_test`). Порт локального PostgreSQL — по окружению разработчика (в README указать, что он настраивается через `DB_*_URL`).

**Фоновая запись истории:** после вычисления формируется ответ; запись — отдельной подпиской `historyService.saveAndTrim(...).contextWrite(...).subscribe(ok, err -> log.error(...))`, не входящей в цепочку ответа. Вставка и удаление всего, что старше 50 последних записей сессии, — в одной транзакции (`TransactionalOperator`); для устранения гонок параллельных запросов одной сессии использовать `pg_advisory_xact_lock(hashtext(session_id))` либо идемпотентную обрезку.

**Фронтенд:** `src/main/resources/static/index.html`, `styles.css`, `app.js` (`fetch` на `/api/v1/calculation` и `/api/v1/history`, cookie отправляется автоматически).

## Зависимости и риски
- Зависимости от других задач: нет.
- Окружение: локальный PostgreSQL запущен, БД `calculator` и `calculator_test` созданы заранее.
- Риск: параллельная запись истории и обрезка до 50 — в одной транзакции с блокировкой по сессии (см. выше).
- Риск: p95 ≤ 30 мс на «холодной» JVM — из замера исключаются первые 200 запросов.
- Риск: фоновая подписка теряет контекст — передавать `sessionId` явно и использовать `contextWrite`.
- Риск: неоднозначность `%` — зафиксирована как «делить на 100».
- Риск: ошибки плавающей точки (`0.1+0.2`) — смягчаются округлением до 12 значащих цифр.
- Риск: контракт API отличается от первоначальной версии (`/api/calculate`, `/api/history` → `/api/v1/calculation`, `/api/v1/history`) из-за правила именования; фронтенд использует новые пути.

## Тестирование
Структура зеркальна коду, `@DisplayName("Класс Xxx")`, `@Nested` со сценариями на русском, методы `testOk`/`testXxx`, тестовые данные — приватными фабричными методами.
- **Unit** (JUnit 5): токенайзер, парсер, приоритеты и ассоциативность, все функции и константы, DEG/RAD, округление, `ExpressionValidator`, ошибки (деление на 0, домен, синтаксис, длина/глубина) — критерии 1–10.
- **Контроллеры** (`@WebFluxTest` + `@ContextConfiguration(classes = {Controller, MapperImpl})` + `@MockitoBean` сервиса + `WebTestClient`): контракт `POST /api/v1/calculation`, `GET`/`DELETE /api/v1/history`, коды ошибок через `GlobalExceptionHandler`, cookie `CALC_SESSION` (`ReactiveContextFilter`).
- **Сервисы** (`@SpringJUnitConfig` + `@MockitoBean` репозитория и `TransactionalOperator` + `StepVerifier`): успешное вычисление пишет историю, ошибочное — нет; ошибка записи не ломает ответ.
- **Интеграционные** (`@SpringBootTest`, профиль `test`, локальный PostgreSQL `calculator_test`): Liquibase применяется на чистую БД, репозиторий возвращает записи по порядку, изоляция сессий, лимит 50 при 55 вычислениях, сохранение истории между запросами.
- **Performance:** нагрузочный тест в `src/test` (например, `WebTestClient` + таймеры, либо Gatling) — 50 RPS, p95 ≤ 30 мс после прогрева 200 запросов.
- **Manual:** UI в браузере — экранные кнопки, физическая клавиатура (Enter/Esc), DEG/RAD, подстановка из истории, очистка, отображение ошибок, перезапуск приложения с той же cookie.

## Оценка и приоритет
L (≈5–7 дней), приоритет: Medium

## Инструкции для агента-исполнителя
- Работай в ветке `feature/engineering-calculator`.
- Стек зафиксирован: Java 21, Spring Boot 3.5.x, WebFlux, R2DBC, Liquibase XML, Gradle (`./gradlew`), Lombok, MapStruct. Не добавляй Docker, Spring Security, Spring MVC, JPA, фронтенд-фреймворки и прочие зависимости сверх перечисленных.
- Не используй `eval`, `ScriptEngine` и сторонние математические движки (exp4j и т. п.) — парсер и вычислитель пиши сам.
- Запрещено: field injection (только `@RequiredArgsConstructor` + `private final`), `block()`, `Thread.sleep`, `ThreadLocal`, импорты `*`, закомментированный мёртвый код, правка применённых changeSet, возврат entity из контроллеров, коммит секретов.
- Код-стайл: 4 пробела, K&R, `@Slf4j` с параметризованными логами на русском, комментарии/Javadoc/пользовательские сообщения на русском, `message` исключений — английский, `userMessage` — русский.
- Порядок (TDD — сначала падающий тест, затем реализация): каркас проекта и Gradle → unit-тесты парсера/вычислителя → парсер/вычислитель → исключения, `GlobalExceptionHandler`, валидатор → `POST /api/v1/calculation` → Liquibase + entity + converters + repository + сервис истории → `ReactiveContextFilter` и cookie → асинхронная запись и обрезка → `GET`/`DELETE /api/v1/history` → UI → нагрузочный тест.
- Параметры БД бери из переменных окружения (`DB_R2DBC_URL`, `DB_JDBC_URL`, `DB_USER`, `DB_PASSWORD`); пароли в репозиторий не коммить.
- Коммиты — короткие английские в стиле `Add …` / `Fix …`.
- Добавь `README.md`: как создать БД `calculator` и `calculator_test`, переменные окружения, запуск и тесты.
- Проверка перед сдачей: `./gradlew clean build`, `./gradlew test` и `./gradlew bootRun` проходят; `http://localhost:8080/` открывается; все критерии приёмки выполнены.
- Если требование неясно или противоречит чему-либо — остановись и задай вопрос, не додумывай.
