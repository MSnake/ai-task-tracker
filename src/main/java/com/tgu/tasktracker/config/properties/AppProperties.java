package com.tgu.tasktracker.config.properties;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Свойства приложения (префикс {@code app}).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Cors cors = new Cors();
    private Icon icon = new Icon();
    private Artifact artifact = new Artifact();
    private Agent agent = new Agent();

    /**
     * Идентификатор экземпляра backend: фиксируется в запусках агентов, чтобы остановку процесса выполнял его владелец.
     * Должен быть стабильным между перезапусками и различным у экземпляров.
     */
    private String instanceId = "local";

    @Getter
    @Setter
    public static class Cors {

        /** Разрешённые источники запросов frontend. */
        private List<String> allowedOrigins = List.of("http://localhost:5173");
    }

    @Getter
    @Setter
    public static class Icon {

        /** Максимальный размер загружаемой иконки, байт. */
        private int maxSizeBytes = 1024 * 1024;

        /** Допустимые типы содержимого иконки. */
        private List<String> allowedContentTypes = List.of("image/png", "image/jpeg", "image/webp", "image/svg+xml");

        /** Максимальная длина эмодзи-иконки, символов. */
        private int maxEmojiLength = 16;
    }

    @Getter
    @Setter
    public static class Artifact {

        /** Максимальный размер файла-артефакта, байт. */
        private int maxSizeBytes = 10 * 1024 * 1024;

        /** Допустимые расширения файлов (в нижнем регистре, без точки). */
        private List<String> allowedExtensions = List.of("txt", "md", "json", "csv", "xml", "yaml", "yml", "log",
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "rtf", "zip",
                "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg");

        /** Максимальное число артефактов у задачи. */
        private int maxPerTask = 50;
    }

    @Getter
    @Setter
    public static class Agent {

        /** Разрешён ли запуск агентов из интерфейса. */
        private boolean enabled = true;

        /** Идентификатор агента по умолчанию; если он не установлен локально, берётся первый доступный. */
        private String defaultId = "pi";

        /** Известные агенты; доступными считаются те, чей исполняемый файл найден в PATH. */
        private List<Profile> profiles = List.of(
                new Profile("pi", "pi", List.of("pi", "-p", "{prompt}")),
                new Profile("opencode", "OpenCode", List.of("opencode", "run", "{prompt}")),
                new Profile("claude", "Claude Code", List.of("claude", "-p", "{prompt}")),
                new Profile("codex", "Codex", List.of("codex", "exec", "{prompt}")));

        /** Время жизни кэша списка моделей агента. */
        private Duration modelsCacheTtl = Duration.ofMinutes(10);

        /** Максимальное время выполнения команды получения списка моделей. */
        private Duration modelsTimeout = Duration.ofSeconds(30);

        /** Каталоги задач: корень и хуки жизненного цикла. */
        private TaskDir taskDir = new TaskDir();

        /** Каталог журналов вывода агентов. */
        private String logDir = "logs/agent";
        /** Период проверки запусков наблюдателем (остановка по запросу, простой). */
        private Duration watchdogInterval = Duration.ofSeconds(10);
        /** Время без изменений лога, после которого активный запуск считается зависшим и останавливается. */
        private Duration idleTimeout = Duration.ofMinutes(30);
        /** Время ожидания корректного завершения процесса агента до принудительного. */
        private Duration stopTimeout = Duration.ofSeconds(5);
        /** Размер хвоста лога по умолчанию, КБ. */
        private int logTailKb = 200;

        /** Максимум одновременно активных запусков агентов (учитывает все экземпляры backend); действует на пакетный запуск. */
        private int maxConcurrent = 10;

        /**
         * Файл политики агентов {@code WORKFLOW.md} (front matter + шаблон задания). Нет файла - действуют значения этого
         * раздела; значения из файла переопределяют default-id, max-concurrent, idle-timeout, hook-timeout, хуки и задание.
         */
        private String workflowFile = "WORKFLOW.md";

        /** Файл руководства для агента; в задании подставляется как абсолютный путь ({{guidePath}}), так как каталог задачи пуст. */
        private String guidePath = "docs/agent-guide.md";

        /**
         * Шаблон задания агенту (Mustache) по умолчанию, если в WORKFLOW.md нет тела: {{task.key}} - ключ задачи (TEAM-1),
         * {{task.id}} - UUID, {{task.title}}, {{task.description}}, {{guidePath}} - путь руководства.
         */
        private String taskPrompt = "Работай над задачей {{task.key}} (UUID {{task.id}}) в трекере задач через MCP-сервер task-tracker. "
                + "Сначала вызови get_task, соблюдай руководство {{guidePath}}. Если у задачи ручное исполнение (aiExecution = false) - ничего не делай. "
                + "Прочитай комментарии к задаче и учти замечания. Ты исполнитель: прочитай AGENTS.md и skills/INDEX.md в каталоге задачи "
                + "и выбери по содержанию задачи подходящие навыки из skills/executor/.";


        /** Диспетчер: автоматический опрос доски и запуск агентов. */
        private Dispatcher dispatcher = new Dispatcher();

        /**
         * Шаблон задания AI-Reviewer (Mustache) по умолчанию, если в WORKFLOW.md нет ключа review-prompt; переменные те же,
         * что у {@link #taskPrompt}.
         */
        private String reviewPrompt = "Проверь результат задачи {{task.key}} (UUID {{task.id}}) в трекере задач через MCP-сервер task-tracker. "
                + "Ты AI-Reviewer: работай независимо от исполнителя и ничего не правь. Прочитай AGENTS.md и skills/INDEX.md в каталоге "
                + "задачи и выбери по содержанию задачи подходящие навыки проверки из skills/reviewer/. Вызови get_task, изучи описание, "
                + "решение, вложения, комментарии и результат в каталоге задачи, соблюдай руководство {{guidePath}}. Заверши проверку "
                + "вызовом submit_review: замечаний нет - approved=true; есть замечания - approved=false и comment с перечнем замечаний.";

        /** Проверка результата агентом AI-Reviewer; значения переопределяются ключом review в WORKFLOW.md. */
        private Review review = new Review();

        /** Повтор сбойных запусков агента диспетчером; значения переопределяются ключом retry в WORKFLOW.md. */
        private Retry retry = new Retry();

    }

    /**
     * Проверка результата агентом AI-Reviewer.
     */
    @Getter
    @Setter
    public static class Review {

        /** Максимум кругов «исполнитель → AI-Reviewer → Analyse» подряд, после которых задачу забирает человек. */
        private int maxRounds = 10;
    }

    /**
     * Повтор сбойных запусков: лимит попыток и экспоненциальная пауза.
     */
    @Getter
    @Setter
    public static class Retry {

        /** Максимум попыток подряд, включая первую; 1 — повтор выключен. */
        private int maxAttempts = 3;

        /** Пауза после первой попытки; далее удваивается. */
        private Duration backoff = Duration.ofMinutes(1);

        /** Потолок паузы между попытками. */
        private Duration maxBackoff = Duration.ofMinutes(10);
    }

    /**
     * Диспетчер: периодически берёт готовые задачи и запускает агентов; выключен по умолчанию, потому что агенты тратят
     * токены без участия человека.
     */
    @Getter
    @Setter
    public static class Dispatcher {

        /** Включён ли автозапуск агентов. */
        private boolean enabled = false;

        /** Пауза между опросами доски. */
        private Duration interval = Duration.ofSeconds(30);
    }

    /**
     * Каталоги задач: у каждой задачи свой каталог {@code <root>/<КОД>/<КОД>-<НОМЕР>}, в котором работает агент.
     */
    @Getter
    @Setter
    public static class TaskDir {

        /** Корень каталогов задач; на нескольких экземплярах backend должен быть общим томом. */
        private String root = "workspaces";

        /**
         * Каталог шаблона: его файлы (например, {@code opencode.json} с подключением MCP-сервера трекера) копируются в каталог
         * задачи после {@code after_create}; существующие файлы не перезаписываются. Пусто или нет каталога — не копируется.
         */
        private String templateDir = "agent-template";

        /** Максимальное время выполнения одного хука. */
        private Duration hookTimeout = Duration.ofMinutes(5);

        /** Хуки жизненного цикла каталога. */
        private Hooks hooks = new Hooks();
    }

    /**
     * Хуки каталога задачи: команды без shell (список аргументов). В аргументах подставляются {@code {taskKey}},
     * {@code {workspaceCode}} и {@code {directory}}; в окружение передаются {@code TASK_KEY} и {@code WORKSPACE_CODE}.
     */
    @Getter
    @Setter
    public static class Hooks {

        /** Один раз после создания каталога (например, клонирование репозитория). */
        private List<String> afterCreate = List.of();

        /** Перед каждым запуском агента в каталоге. */
        private List<String> beforeRun = List.of();

        /** После завершения агента; сбой не меняет статус запуска. */
        private List<String> afterRun = List.of();

        /** Перед удалением каталога; сбой не мешает удалению. */
        private List<String> beforeRemove = List.of();
    }

    /**
     * Профиль агента: команда запуска без shell; подстановка {prompt} — задание агенту.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    public static class Profile {

        /** Идентификатор агента (хранится в задаче). */
        private String id;

        /** Название для интерфейса. */
        private String name;

        /** Команда запуска; первый элемент — исполняемый файл. */
        private List<String> command;

        /**
         * Аргументы выбора модели, например {@code [--model, "{model}"]}; вставляются в команду перед заданием.
         * Пусто — агент не поддерживает выбор модели.
         */
        private List<String> modelArgs = List.of();

        /** Команда получения списка моделей агента; пусто — берётся {@link #models}. */
        private List<String> modelsCommand = List.of();

        /** Формат вывода {@link #modelsCommand}. */
        private ModelsFormat modelsFormat = ModelsFormat.LINES;

        /** Статический список моделей, если у агента нет команды их получения. */
        private List<String> models = List.of();

        /** Модель агента по умолчанию, заданная явно; приоритетнее {@link #defaultModelFile}. */
        private String defaultModel;

        /** JSON-файл настроек агента (допускаются комментарии), из которого читается модель по умолчанию; {@code ~} — домашний каталог. */
        private String defaultModelFile;

        /** Поля JSON-файла {@link #defaultModelFile}, значения которых через «/» образуют модель (например, провайдер и модель). */
        private List<String> defaultModelFields = List.of();

        public Profile(String id, String name, List<String> command) {
            this.id = id;
            this.name = name;
            this.command = command;
        }

        /** Формат журнала вывода агента: как показывать лог запуска. */
        private LogFormat logFormat = LogFormat.TEXT;
    }

    /** Формат журнала вывода агента. */
    public enum LogFormat {

        /** Текст как есть (по умолчанию). */
        TEXT,

        /** Построчный JSON-поток {@code pi --mode json}: показываются вызовы инструментов и текст ассистента. */
        PI_JSON
    }

    /** Формат вывода команды списка моделей. */
    public enum ModelsFormat {

        /** Каждая непустая строка — идентификатор модели. */
        LINES,

        /** Таблица с заголовком: первая колонка — провайдер, вторая — модель; идентификатор {@code провайдер/модель}. */
        TABLE
    }
}
