export type TaskStatus = 'BACKLOG' | 'ANALYSE' | 'DEVELOP' | 'CHECKING' | 'DONE' | 'REVISION';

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
  unansweredQuestionsCount?: number | null;
  questions?: Question[] | null;
  createTime: string;
  lastModifyTime: string;
}

export interface TaskInput {
  title: string;
  manual?: boolean;
  description?: string;
  dueDate?: string | null;
  status?: TaskStatus;
}

export const BOARD_STATUSES: { status: TaskStatus; title: string }[] = [
  { status: 'BACKLOG', title: 'Backlog' },
  { status: 'ANALYSE', title: 'Analyse' },
  { status: 'DEVELOP', title: 'Develop' },
  { status: 'CHECKING', title: 'Checking' },
  { status: 'DONE', title: 'Done' },
];
