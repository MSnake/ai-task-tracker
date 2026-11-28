---
# Политика агентов. Перечитывается без перезапуска backend (по изменению времени и размера файла).
# Пропущенный ключ - значение из application.yml (app.agent.*). Неизвестный ключ - ошибка.
default-agent: pi
max-concurrent: 10
idle-timeout: PT30M
hook-timeout: PT5M
# Статусы задач, которые диспетчер (app.agent.dispatcher.enabled) берёт в работу автоматически.
active-statuses: [BACKLOG, ANALYSE, IN_PROGRESS]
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
Сначала вызови get_task, соблюдай руководство {{guidePath}}. Если у задачи метка Manual - ничего не делай.
