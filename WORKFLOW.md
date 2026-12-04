---
# Политика агентов. Перечитывается без перезапуска backend (по изменению времени и размера файла).
# Пропущенный ключ - значение из application.yml (app.agent.*). Неизвестный ключ - ошибка.
default-agent: pi
max-concurrent: 10
idle-timeout: PT30M
hook-timeout: PT5M
# Статусы задач, которые диспетчер (app.agent.dispatcher.enabled) берёт в работу автоматически.
active-statuses: [BACKLOG, ANALYSE, IN_PROGRESS]
# Повтор сбойных запусков (FAILED) диспетчером: всего попыток с первой (1 - выключен), пауза после первой и её потолок.
# Пауза после попытки n = min(backoff * 2^(n-1), max-backoff). Пропущенные ключи - app.agent.retry из application.yml.
retry:
  max-attempts: 3
  backoff: PT1M
  max-backoff: PT10M
hooks:
  # Команды без shell (список аргументов). Плейсхолдеры {taskKey}, {workspaceCode}, {directory}.
  # Пример: клонировать репозиторий проекта в каталог задачи
  # after-create: [git, clone, "https://example.org/team/project.git", "."]
  after-create: []
  before-run: []
  after-run: []
  before-remove: []
---
Работай над задачей {{task.key}} (UUID {{task.id}}) в трекере задач через MCP-сервер task-tracker.
Сначала вызови get_task, соблюдай руководство {{guidePath}}. Если у задачи ручное исполнение (aiExecution = false) - ничего не делай. Прочитай комментарии к задаче и учти замечания.
Ты исполнитель: прочитай AGENTS.md и skills/INDEX.md в каталоге задачи и выбери по содержанию задачи подходящие навыки из skills/executor/.
