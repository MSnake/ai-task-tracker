import type { Question, Task } from '../api/types';

export function makeTask(overrides: Partial<Task> = {}): Task {
  return {
    id: 't1',
    title: 'Подготовить отчёт',
    description: 'Собрать метрики',
    status: 'BACKLOG',
    iconType: 'DEFAULT',
    createTime: '2026-10-21T10:00:00Z',
    lastModifyTime: '2026-10-21T10:00:00Z',
    questionsCount: 0,
    unansweredQuestionsCount: 0,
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
