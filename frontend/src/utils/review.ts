import type { Task } from '../api/types';

/**
 * Состояние проверки под названием карточки: в Checking — идёт проверка AI-Reviewer или задача ждёт проверки,
 * в Analyse после замечаний — «есть замечания проверки»; в остальных статусах состояния нет.
 */
export function reviewState(task: Task, reviewing: boolean): string | null {
  if (task.status === 'CHECKING') {
    return reviewing ? 'проверяет AI-Reviewer' : 'ждёт проверки';
  }
  if (task.status === 'ANALYSE' && task.reviewRejected) {
    return 'есть замечания проверки';
  }
  return null;
}
