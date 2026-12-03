export type TaskStatus = 'BACKLOG' | 'ANALYSE' | 'IN_PROGRESS' | 'CHECKING' | 'DONE' | 'REVISION';

export type TaskIconType = 'DEFAULT' | 'EMOJI' | 'IMAGE';

export interface Question {
  id: string;
  taskId: string;
  text: string;
  createTime: string;
  answer?: string | null;
  answerTime?: string | null;
}

export interface Task {
  id: string;
  /** Ключ задачи: код рабочей области и номер, например TEAM-7. */
  key?: string | null;
  workspaceId?: string | null;
  workspaceCode?: string | null;
  number?: number | null;
  createdByAgent?: boolean | null;
  title: string;
  description?: string | null;
  status: TaskStatus;
  iconType: TaskIconType;
  iconEmoji?: string | null;
  iconUrl?: string | null;
  dueDate?: string | null;
  questionsCount?: number | null;
  /** AI исполнение: false - ручное исполнение, агенты задачу не берут. */
  aiExecution?: boolean | null;
  agent?: string | null;
  agentModel?: string | null;
  unansweredQuestionsCount?: number | null;
  questions?: Question[] | null;
  solution?: string | null;
  artifacts?: Artifact[] | null;
  createTime: string;
  lastModifyTime: string;
}

export interface TaskInput {
  title: string;
  workspaceId?: string;
  aiExecution?: boolean;
  agent?: string;
  agentModel?: string;
  solution?: string;
  description?: string;
  dueDate?: string | null;
  status?: TaskStatus;
}

export const BOARD_STATUSES: { status: TaskStatus; title: string }[] = [
  { status: 'BACKLOG', title: 'Backlog' },
  { status: 'ANALYSE', title: 'Analyse' },
  { status: 'IN_PROGRESS', title: 'In Progress' },
  { status: 'CHECKING', title: 'Checking' },
  { status: 'DONE', title: 'Done' },
];

/** Рабочая область: группа задач с кодом; от кода строится ключ задачи. */
export interface Workspace {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  owner?: string | null;
  aiExecution: boolean;
  isDefault: boolean;
  tasksCount: number;
  createTime: string;
  lastModifyTime: string;
}

/** Данные для создания или изменения рабочей области (код при изменении игнорируется). */
export interface WorkspaceInput {
  code?: string;
  name?: string;
  description?: string;
  owner?: string;
  aiExecution?: boolean;
  isDefault?: boolean;
}

export type ArtifactType = 'FILE' | 'LINK';

export interface Artifact {
  id: string;
  taskId: string;
  type: ArtifactType;
  name: string;
  contentType?: string | null;
  size?: number | null;
  url: string;
  viewUrl?: string | null;
  createTime: string;
}

/** Агент, установленный локально. */
export interface AgentInfo {
  id: string;
  name: string;
  isDefault: boolean;
}

export type AgentRunStatus = 'RUNNING' | 'SUCCESS' | 'FAILED' | 'STOPPED';

/** Запуск агента: результат запуска и строка списка запусков. */
export interface AgentRun {
  id: string;
  taskId?: string | null;
  taskTitle?: string | null;
  /** Ключ задачи (TEAM-1). */
  taskKey?: string | null;
  agentId: string;
  model?: string | null;
  pid?: number | null;
  status: AgentRunStatus;
  active: boolean;
  stopRequested: boolean;
  exitCode?: number | null;
  startedAt: string;
  finishedAt?: string | null;
  error?: string | null;
  logFile: string;
  instanceId: string;
  /** Каталог задачи, в котором работает агент. */
  directoryPath?: string | null;
  /** Номер попытки подряд: 1 — первая, больше 1 — автоматический повтор после сбоя. */
  attempt?: number | null;
  /** Лимит попыток из политики WORKFLOW.md (текущее значение). */
  maxAttempts?: number | null;
}

/** Итог пакетного запуска агентов по задачам области или всех областей. */
export interface BatchRunResult {
  runs: AgentRun[];
  eligible: number;
  started: number;
  failed: number;
  skippedByLimit: number;
}

/** Состояние диспетчера автозапуска агентов на этом экземпляре backend. */
export interface DispatcherStatus {
  enabled: boolean;
  /** Пауза между опросами доски (ISO-8601, например PT30S). */
  interval: string;
  lastTickAt?: string | null;
}

/** Итог аварийной остановки всех активных запусков. */
export interface StopAllResult {
  stopped: number;
}

/** Фильтры списка запусков агентов. */
export interface AgentRunFilter {
  taskId?: string;
  status?: AgentRunStatus;
  active?: boolean;
}

/** Модель LLM агента (provider/model); isDefault — модель агента по умолчанию. */
export interface AgentModel {
  id: string;
  isDefault: boolean;
}
