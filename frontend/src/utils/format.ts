import type { AgentRun } from '../api/types';

const pad = (value: number) => String(value).padStart(2, '0');

/** Дата заведения/изменения в локальном часовом поясе: дд.мм.гггг. */
export function formatDate(iso: string): string {
  const date = new Date(iso);
  return `${pad(date.getDate())}.${pad(date.getMonth() + 1)}.${date.getFullYear()}`;
}

/** Дата и время: дд.мм.гггг чч:мм. */
export function formatDateTime(iso: string): string {
  const date = new Date(iso);
  return `${formatDate(iso)} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** Дедлайн хранится как начало дня UTC, поэтому показывается в UTC: дд.мм.гггг. */
export function formatDueDate(iso: string): string {
  const date = new Date(iso);
  return `${pad(date.getUTCDate())}.${pad(date.getUTCMonth() + 1)}.${date.getUTCFullYear()}`;
}

/** Значение для input[type=date] (гггг-мм-дд). */
export function dueDateToInput(iso?: string | null): string {
  return iso ? iso.slice(0, 10) : '';
}

/** Значение input[type=date] -> момент для API (начало дня UTC) либо null. */
export function inputToDueDate(value: string): string | null {
  return value ? `${value}T00:00:00Z` : null;
}

/** Дедлайн просрочен, если его календарная дата раньше сегодняшней (по местному времени). */
export function isOverdue(dueDate?: string | null, now: Date = new Date()): boolean {
  if (!dueDate) {
    return false;
  }
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
  return dueDate.slice(0, 10) < today;
}

/** Длительность запуска: «42 с», «12 м 08 с», «1 ч 05 м»; без конца — до момента {@code now}. */
export function formatDuration(startIso: string, endIso?: string | null, now: Date = new Date()): string {
  const end = endIso ? new Date(endIso) : now;
  const seconds = Math.max(0, Math.floor((end.getTime() - new Date(startIso).getTime()) / 1000));
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (hours > 0) {
    return `${hours} ч ${pad(minutes)} м`;
  }
  if (minutes > 0) {
    return `${minutes} м ${pad(seconds % 60)} с`;
  }
  return `${seconds} с`;
}

/** Номер попытки для повтора: «2 из 3» (без лимита — «2»); у первой попытки и без номера — null. */
export function attemptText(run: Pick<AgentRun, 'attempt' | 'maxAttempts'>): string | null {
  if (!run.attempt || run.attempt <= 1) {
    return null;
  }
  return run.maxAttempts ? `${run.attempt} из ${run.maxAttempts}` : String(run.attempt);
}

/** Подпись попытки под статусом: «попытка 2 из 3» либо null. */
export function attemptLabel(run: Pick<AgentRun, 'attempt' | 'maxAttempts'>): string | null {
  const text = attemptText(run);
  return text ? `попытка ${text}` : null;
}

/** Сбойный запуск на последней попытке при включённых повторах: задача ждёт изменения человеком. */
export function limitExhausted(run: Pick<AgentRun, 'status' | 'attempt' | 'maxAttempts'>): boolean {
  return (
    run.status === 'FAILED' &&
    !!run.attempt &&
    !!run.maxAttempts &&
    run.maxAttempts > 1 &&
    run.attempt >= run.maxAttempts
  );
}
