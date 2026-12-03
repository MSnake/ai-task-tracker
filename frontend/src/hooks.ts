import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { api } from './api/client';
import type { AgentRunFilter, BatchRunResult, Task, TaskInput, TaskStatus, WorkspaceInput } from './api/types';
import { useToast } from './components/Toast';

export type IconChange =
  | { kind: 'keep' }
  | { kind: 'default' }
  | { kind: 'emoji'; emoji: string }
  | { kind: 'file'; file: File };

export const TASKS_KEY = ['tasks'] as const;
export const taskKey = (id: string) => ['task', id] as const;

export function useTasks() {
  return useQuery({ queryKey: TASKS_KEY, queryFn: api.listTasks, refetchInterval: 10_000 });
}

export function useTask(id: string) {
  return useQuery({ queryKey: taskKey(id), queryFn: () => api.getTask(id), refetchInterval: 5_000 });
}

/** Смена статуса с оптимистичным обновлением доски и откатом при ошибке. */
export function useMoveTask() {
  const client = useQueryClient();
  const notify = useToast();
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: TaskStatus }) => api.changeStatus(id, status),
    onMutate: async ({ id, status }) => {
      await client.cancelQueries({ queryKey: TASKS_KEY });
      const previous = client.getQueryData<Task[]>(TASKS_KEY);
      client.setQueryData<Task[]>(TASKS_KEY, (tasks) =>
        tasks?.map((task) => (task.id === id ? { ...task, status } : task)),
      );
      return { previous };
    },
    onError: (error, _variables, context) => {
      if (context?.previous) {
        client.setQueryData(TASKS_KEY, context.previous);
      }
      notify(error instanceof Error ? error.message : 'Не удалось переместить задачу');
    },
    onSettled: () => client.invalidateQueries({ queryKey: TASKS_KEY }),
  });
}

async function applyIcon(id: string, change: IconChange): Promise<void> {
  if (change.kind === 'emoji') {
    await api.setEmoji(id, change.emoji);
  } else if (change.kind === 'file') {
    await api.uploadIcon(id, change.file);
  } else if (change.kind === 'default') {
    await api.resetIcon(id);
  }
}

/** Создание или редактирование задачи вместе с изменением иконки. */
export function useSaveTask() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, input, icon }: { id?: string; input: TaskInput; icon: IconChange }) => {
      const saved = id ? await api.updateTask(id, input) : await api.createTask(input);
      await applyIcon(saved.id, icon);
      return saved;
    },
    onSettled: (_data, _error, variables) => {
      client.invalidateQueries({ queryKey: TASKS_KEY });
      if (variables.id) {
        client.invalidateQueries({ queryKey: taskKey(variables.id) });
      }
    },
  });
}

/** Операции журнала вопросов и удаление задачи; после каждой обновляются доска и карточка. */
export function useTaskActions(taskId: string) {
  const client = useQueryClient();
  const refresh = () => {
    client.invalidateQueries({ queryKey: TASKS_KEY });
    client.invalidateQueries({ queryKey: taskKey(taskId) });
  };
  const options = { onSettled: refresh };
  return {
    answer: useMutation({
      mutationFn: ({ id, answer }: { id: string; answer: string }) => api.setAnswer(taskId, id, answer),
      ...options,
    }),
    deleteAnswer: useMutation({ mutationFn: (id: string) => api.deleteAnswer(taskId, id), ...options }),
    deleteQuestion: useMutation({ mutationFn: (id: string) => api.deleteQuestion(taskId, id), ...options }),
    addComment: useMutation({ mutationFn: (text: string) => api.addComment(taskId, text), ...options }),
    deleteComment: useMutation({ mutationFn: (id: string) => api.deleteComment(taskId, id), ...options }),
    uploadArtifact: useMutation({ mutationFn: (file: File) => api.uploadArtifact(taskId, file), ...options }),
    addLink: useMutation({
      mutationFn: ({ url, name }: { url: string; name: string }) => api.addLink(taskId, url, name),
      ...options,
    }),
    deleteArtifact: useMutation({ mutationFn: (id: string) => api.deleteArtifact(taskId, id), ...options }),
    deleteTask: useMutation({ mutationFn: () => api.deleteTask(taskId), ...options }),
  };
}

/** Запуск агента для одной задачи (кнопка в карточке). */
export function useRunAgent() {
  const notify = useToast();
  return useMutation({
    mutationFn: (taskId: string) => api.runAgentForTask(taskId),
    onSuccess: () => notify('Агент запущен для задачи'),
    onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось запустить агента'),
  });
}

/** Текст уведомления об итоге пакетного запуска. */
function batchMessage(result: BatchRunResult): string {
  if (result.eligible === 0) {
    return 'Нет задач для запуска';
  }
  let message = `Запущено агентов: ${result.started} из ${result.eligible}`;
  const notes: string[] = [];
  if (result.skippedByLimit > 0) {
    notes.push('остальные не запущены из-за лимита одновременных запусков');
  }
  if (result.failed > 0) {
    notes.push(`не удалось запустить: ${result.failed}`);
  }
  if (notes.length > 0) {
    message += ` (${notes.join('; ')})`;
  }
  return message;
}

/** Пакетный запуск агентов: по задачам области (код) или всех областей (без кода). */
export function useRunAgents() {
  const notify = useToast();
  return useMutation({
    mutationFn: (workspaceCode?: string) => api.runAgents(workspaceCode),
    onSuccess: (result) => notify(batchMessage(result)),
    onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось запустить агентов'),
  });
}

export const WORKSPACES_KEY = ['workspaces'] as const;

export function useWorkspaces() {
  return useQuery({ queryKey: WORKSPACES_KEY, queryFn: api.listWorkspaces, refetchInterval: 15_000 });
}

/** Создание или изменение рабочей области; обновляются области и задачи (счётчики, ключи). */
export function useSaveWorkspace() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id?: string; input: WorkspaceInput }) =>
      id ? api.updateWorkspace(id, input) : api.createWorkspace(input),
    onSettled: () => {
      client.invalidateQueries({ queryKey: WORKSPACES_KEY });
      client.invalidateQueries({ queryKey: TASKS_KEY });
    },
  });
}

export function useDeleteWorkspace() {
  const client = useQueryClient();
  const notify = useToast();
  return useMutation({
    mutationFn: (id: string) => api.deleteWorkspace(id),
    onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось удалить рабочую область'),
    onSettled: () => {
      client.invalidateQueries({ queryKey: WORKSPACES_KEY });
      client.invalidateQueries({ queryKey: TASKS_KEY });
    },
  });
}

export const AGENT_RUNS_KEY = ['agent-runs'] as const;

/** Запуски агентов по фильтру; список обновляется каждые 3 секунды. */
export function useAgentRuns(filter: AgentRunFilter = {}) {
  return useQuery({
    queryKey: [...AGENT_RUNS_KEY, filter],
    queryFn: () => api.listAgentRuns(filter),
    refetchInterval: 3_000,
  });
}

/** Число активных запусков (бейдж на кнопке «Запуски агентов»). */
export function useActiveAgentRunCount(): number {
  const { data } = useQuery({
    queryKey: [...AGENT_RUNS_KEY, 'active-count'],
    queryFn: () => api.listAgentRuns({ active: true }),
    refetchInterval: 5_000,
  });
  return Array.isArray(data) ? data.length : 0;
}

/** Остановка запуска агента; список запусков обновляется в любом случае. */
export function useStopAgentRun() {
  const client = useQueryClient();
  const notify = useToast();
  return useMutation({
    mutationFn: (id: string) => api.stopAgentRun(id),
    onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось остановить агента'),
    onSettled: () => client.invalidateQueries({ queryKey: AGENT_RUNS_KEY }),
  });
}

/** Аварийная остановка всех активных запусков; список запусков обновляется в любом случае. */
export function useStopAllAgentRuns() {
  const client = useQueryClient();
  const notify = useToast();
  return useMutation({
    mutationFn: () => api.stopAllAgentRuns(),
    onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось остановить агентов'),
    onSettled: () => client.invalidateQueries({ queryKey: AGENT_RUNS_KEY }),
  });
}

/** Состояние диспетчера автозапуска (включён ли, интервал, последний тик). */
export function useDispatcherStatus() {
  return useQuery({
    queryKey: [...AGENT_RUNS_KEY, 'dispatcher'],
    queryFn: () => api.getDispatcherStatus(),
    refetchInterval: 15_000,
  });
}

/** Хвост лога запуска; у активного запуска обновляется каждые 2 секунды. */
export function useAgentRunLog(id: string | null, active: boolean) {
  return useQuery({
    queryKey: [...AGENT_RUNS_KEY, 'log', id],
    queryFn: () => api.getAgentRunLog(id as string),
    enabled: Boolean(id),
    refetchInterval: active ? 2_000 : false,
  });
}

/** Агенты, установленные локально (отмеченный isDefault — выбран по умолчанию). */
export function useAgents() {
  return useQuery({ queryKey: ['agents'], queryFn: api.listAgents, staleTime: 60_000 });
}

/** Модели LLM выбранного агента (отмеченная isDefault — модель агента по умолчанию). */
export function useAgentModels(agentId: string | undefined) {
  return useQuery({
    queryKey: ['agents', agentId, 'models'],
    queryFn: () => api.listAgentModels(agentId as string),
    enabled: Boolean(agentId),
    staleTime: 10 * 60_000,
  });
}

/** Выбор агента и модели LLM: пустая модель означает «модель агента по умолчанию». */
/** Сохраняет галочку «AI-Review» задачи (проверка результата агентом AI-Reviewer). */
export function useSetAiCheck(task: Task) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (aiCheck: boolean) =>
      api.updateTask(task.id, {
        title: task.title,
        description: task.description ?? '',
        dueDate: task.dueDate ?? null,
        aiCheck,
      }),
    onSettled: () => {
      client.invalidateQueries({ queryKey: TASKS_KEY });
      client.invalidateQueries({ queryKey: taskKey(task.id) });
    },
  });
}

export interface AgentChoice {
  agent: string;
  agentModel: string;
}

/** Сохраняет выбор агента исполнения и его модели в задаче. */
export function useSetTaskAgent(task: Task) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ agent, agentModel }: AgentChoice) =>
      api.updateTask(task.id, {
        title: task.title,
        description: task.description ?? '',
        dueDate: task.dueDate ?? null,
        agent,
        agentModel,
      }),
    onSettled: () => {
      client.invalidateQueries({ queryKey: TASKS_KEY });
      client.invalidateQueries({ queryKey: taskKey(task.id) });
    },
  });
}
