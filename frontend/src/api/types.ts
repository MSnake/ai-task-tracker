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
  title: string;
  description?: string | null;
  status: TaskStatus;
  iconType: TaskIconType;
  iconEmoji?: string | null;
  iconUrl?: string | null;
  dueDate?: string | null;
  questionsCount?: number | null;
  manual?: boolean | null;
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
  manual?: boolean;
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
