import type { AgentRun, Question, Task, TaskComment, Workspace } from '../api/types';

export function makeTask(overrides: Partial<Task> = {}): Task {
  return {
    id: 't1',
    key: 'TEAM-1',
    workspaceId: 'w1',
    workspaceCode: 'TEAM',
    number: 1,
    title: 'Подготовить отчёт',
    description: 'Собрать метрики',
    status: 'BACKLOG',
    iconType: 'DEFAULT',
    aiExecution: true,
    aiCheck: false,
    createTime: '2026-10-21T10:00:00Z',
    lastModifyTime: '2026-10-21T10:00:00Z',
    questionsCount: 0,
    unansweredQuestionsCount: 0,
    ...overrides,
  };
}

export function makeWorkspace(overrides: Partial<Workspace> = {}): Workspace {
  return {
    id: 'w1',
    code: 'TEAM',
    name: 'Команда разработки',
    description: 'Основной продукт',
    owner: null,
    aiExecution: true,
    aiCheck: false,
    isDefault: false,
    tasksCount: 0,
    createTime: '2026-11-27T10:00:00Z',
    lastModifyTime: '2026-11-27T10:00:00Z',
    ...overrides,
  };
}

export function makeQuestion(overrides: Partial<Question> = {}): Question {
  return {
    id: 'q1',
    taskId: 't1',
    text: 'Какой формат нужен?',
    createTime: '2026-10-21T10:00:00Z',
    answer: null,
    answerTime: null,
    ...overrides,
  };
}

export function makeRun(overrides: Partial<AgentRun> = {}): AgentRun {
  return {
    id: 'r1',
    taskId: 't1',
    taskTitle: 'Подготовить отчёт',
    agentId: 'pi',
    model: 'anthropic/claude-sonnet',
    pid: 4242,
    status: 'RUNNING',
    active: true,
    stopRequested: false,
    exitCode: null,
    startedAt: '2026-11-26T18:02:14Z',
    finishedAt: null,
    error: null,
    logFile: 'logs/agent/agent-t1.log',
    instanceId: 'host-a:8080',
    directoryPath: null,
    ...overrides,
  };
}

export function makeComment(overrides: Partial<TaskComment> = {}): TaskComment {
  return {
    id: 'c1',
    taskId: 't1',
    authorType: 'HUMAN',
    kind: 'COMMENT',
    text: 'Не трогай настройки из application-local.yml',
    createTime: '2026-12-01T10:05:00Z',
    ...overrides,
  };
}
