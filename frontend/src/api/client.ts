import type {
  AgentInfo,
  AgentModel,
  AgentRun,
  AgentRunFilter,
  Artifact,
  BatchRunResult,
  DispatcherStatus,
  Question,
  StopAllResult,
  Task,
  TaskComment,
  TaskInput,
  TaskStatus,
  Workspace,
  WorkspaceInput,
} from './types';

export class ApiError extends Error {
  constructor(
    message: string,
    public status: number,
  ) {
    super(message);
  }
}

const BASE = '/api/v1/task';
const WORKSPACE_BASE = '/api/v1/workspace';

async function send(url: string, init?: RequestInit): Promise<Response> {
  let response: Response;
  try {
    response = await fetch(url, init);
  } catch {
    throw new ApiError('Нет связи с сервером', 0);
  }
  if (!response.ok) {
    let message = 'Не удалось выполнить запрос';
    try {
      const body = await response.json();
      if (body?.message) {
        message = body.message;
      }
    } catch {
      /* тело ответа не JSON — оставляем сообщение по умолчанию */
    }
    throw new ApiError(message, response.status);
  }
  return response;
}

async function requestText(url: string): Promise<string> {
  return (await send(url)).text();
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await send(url, init);
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

function json(method: string, body?: unknown): RequestInit {
  return {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  };
}

export const api = {
  listTasks: () => request<Task[]>(BASE),
  getTask: (id: string) => request<Task>(`${BASE}/${id}`),
  createTask: (input: TaskInput) => request<Task>(BASE, json('POST', input)),
  updateTask: (id: string, input: TaskInput) => request<Task>(`${BASE}/${id}`, json('PUT', input)),
  changeStatus: (id: string, status: TaskStatus) =>
    request<Task>(`${BASE}/${id}/status`, json('PATCH', { status })),
  deleteTask: (id: string) => request<void>(`${BASE}/${id}`, { method: 'DELETE' }),

  setEmoji: (id: string, emoji: string) => request<Task>(`${BASE}/${id}/icon`, json('PUT', { emoji })),
  uploadIcon: (id: string, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return request<Task>(`${BASE}/${id}/icon`, { method: 'PUT', body: form });
  },
  resetIcon: (id: string) => request<Task>(`${BASE}/${id}/icon`, { method: 'DELETE' }),

  uploadArtifact: (taskId: string, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return request<Artifact>(`${BASE}/${taskId}/artifact`, { method: 'POST', body: form });
  },
  addLink: (taskId: string, url: string, name: string) =>
    request<Artifact>(`${BASE}/${taskId}/artifact/link`, json('POST', { url, name })),
  deleteArtifact: (taskId: string, id: string) =>
    request<void>(`${BASE}/${taskId}/artifact/${id}`, { method: 'DELETE' }),

  listWorkspaces: () => request<Workspace[]>(WORKSPACE_BASE),
  createWorkspace: (input: WorkspaceInput) => request<Workspace>(WORKSPACE_BASE, json('POST', input)),
  updateWorkspace: (id: string, input: WorkspaceInput) =>
    request<Workspace>(`${WORKSPACE_BASE}/${id}`, json('PUT', input)),
  deleteWorkspace: (id: string) => request<void>(`${WORKSPACE_BASE}/${id}`, { method: 'DELETE' }),

  listAgents: () => request<AgentInfo[]>('/api/v1/agent'),
  listAgentModels: (agentId: string) =>
    request<AgentModel[]>('/api/v1/agent/' + encodeURIComponent(agentId) + '/model'),
  /** Пакетный запуск: по агенту на подходящую задачу области (код) или всех областей (без кода). */
  runAgents: (workspaceCode?: string) =>
    request<BatchRunResult>(
      '/api/v1/agent/run' + (workspaceCode ? '?workspaceCode=' + encodeURIComponent(workspaceCode) : ''),
      { method: 'POST' },
    ),
  runAgentForTask: (taskId: string) => request<AgentRun>(`${BASE}/${taskId}/agent/run`, { method: 'POST' }),

  listAgentRuns: (filter: AgentRunFilter = {}) => {
    const params = new URLSearchParams();
    if (filter.taskId) {
      params.set('taskId', filter.taskId);
    }
    if (filter.status) {
      params.set('status', filter.status);
    }
    if (filter.active !== undefined) {
      params.set('active', String(filter.active));
    }
    const query = params.toString();
    return request<AgentRun[]>('/api/v1/agent/run' + (query ? '?' + query : ''));
  },
  stopAgentRun: (id: string) => request<AgentRun>(`/api/v1/agent/run/${id}/stop`, { method: 'POST' }),
  stopAllAgentRuns: () => request<StopAllResult>('/api/v1/agent/run/stop-all', { method: 'POST' }),
  getDispatcherStatus: () => request<DispatcherStatus>('/api/v1/agent/dispatcher'),
  getAgentRunLog: (id: string) => requestText(`/api/v1/agent/run/${id}/log`),

  addQuestion: (taskId: string, text: string) =>
    request<Question>(`${BASE}/${taskId}/question`, json('POST', { text })),
  deleteQuestion: (taskId: string, id: string) =>
    request<void>(`${BASE}/${taskId}/question/${id}`, { method: 'DELETE' }),
  setAnswer: (taskId: string, id: string, answer: string) =>
    request<Question>(`${BASE}/${taskId}/question/${id}/answer`, json('PUT', { answer })),
  addComment: (taskId: string, text: string) => request<TaskComment>(`${BASE}/${taskId}/comment`, json('POST', { text })),
  deleteComment: (taskId: string, id: string) =>
    request<void>(`${BASE}/${taskId}/comment/${id}`, { method: 'DELETE' }),
  deleteAnswer: (taskId: string, id: string) =>
    request<Question>(`${BASE}/${taskId}/question/${id}/answer`, { method: 'DELETE' }),
};
