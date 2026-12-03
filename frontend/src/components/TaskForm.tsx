import { useState } from 'react';
import type { FormEvent } from 'react';

import type { Task, Workspace } from '../api/types';
import type { IconChange } from '../hooks';
import { dueDateToInput, inputToDueDate } from '../utils/format';
import { TaskIcon } from './TaskIcon';

export const MAX_ICON_BYTES = 1024 * 1024;
export const ICON_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/svg+xml'];
const EMOJI_PRESETS = ['🚀', '🤖', '🔥', '✅', '📌', '💡'];

export interface TaskFormValues {
  title: string;
  description: string;
  aiExecution: boolean;
  aiCheck: boolean;
  solution: string;
  dueDate: string | null;
  icon: IconChange;
  /** Рабочая область новой задачи; при редактировании не передаётся. */
  workspaceId?: string;
}

interface Props {
  task?: Task;
  /** Область доски, на которой создаётся задача: поле выбора области скрыто. */
  fixedWorkspace?: Workspace;
  /** Области для выбора на общей доске (только при создании). */
  workspaces?: Workspace[];
  busy?: boolean;
  onSubmit: (values: TaskFormValues) => void;
  onCancel: () => void;
}

type IconMode = 'default' | 'emoji' | 'file';

const MODES: { mode: IconMode; label: string }[] = [
  { mode: 'default', label: 'По умолчанию' },
  { mode: 'emoji', label: 'Эмодзи' },
  { mode: 'file', label: 'Картинка' },
];

/** Форма создания и редактирования задачи (заголовок, описание, дедлайн, иконка). */
export function TaskForm({ task, fixedWorkspace, workspaces, busy = false, onSubmit, onCancel }: Props) {
  const [solution, setSolution] = useState(task?.solution ?? '');
  const needsWorkspace = !task && !fixedWorkspace;
  const [chosenWorkspaceId, setChosenWorkspaceId] = useState<string | null>(null);
  const [workspaceError, setWorkspaceError] = useState('');
  const workspaceId =
    chosenWorkspaceId ?? fixedWorkspace?.id ?? (needsWorkspace ? workspaces?.find((item) => item.isDefault)?.id : undefined) ?? '';
  const selectedWorkspace = fixedWorkspace ?? workspaces?.find((item) => item.id === workspaceId);
  // «AI исполнение» следует значению области, пока пользователь не изменил чекбокс вручную
  const [aiExecutionOverride, setAiExecutionOverride] = useState<boolean | null>(task ? task.aiExecution !== false : null);
  const aiExecution = aiExecutionOverride ?? selectedWorkspace?.aiExecution !== false;
  // «AI-Review» следует значению области; при ручном исполнении недоступен и всегда выключен
  const [aiCheckOverride, setAiCheckOverride] = useState<boolean | null>(task ? task.aiCheck === true : null);
  const aiCheck = aiExecution && (aiCheckOverride ?? selectedWorkspace?.aiCheck === true);
  const [title, setTitle] = useState(task?.title ?? '');
  const [description, setDescription] = useState(task?.description ?? '');
  const [dueDate, setDueDate] = useState(dueDateToInput(task?.dueDate));
  const [mode, setMode] = useState<IconMode>(task?.iconType === 'EMOJI' ? 'emoji' : 'default');
  const [emoji, setEmoji] = useState(task?.iconEmoji ?? '');
  const [file, setFile] = useState<File | null>(null);
  const [iconTouched, setIconTouched] = useState(false);
  const [titleError, setTitleError] = useState('');
  const [iconError, setIconError] = useState('');

  const chooseMode = (next: IconMode) => {
    setMode(next);
    setIconTouched(true);
    setIconError('');
  };

  const changeEmoji = (value: string) => {
    setEmoji(value);
    setIconTouched(true);
    setIconError('');
  };

  const chooseFile = (selected: File | null) => {
    setIconError('');
    setFile(null);
    if (!selected) {
      return;
    }
    if (!ICON_TYPES.includes(selected.type)) {
      setIconError('Неподдерживаемый тип файла. Допустимы png, jpg, webp и svg');
      return;
    }
    if (selected.size > MAX_ICON_BYTES) {
      setIconError('Размер файла превышает 1 МБ');
      return;
    }
    setFile(selected);
    setIconTouched(true);
  };

  const buildIcon = (): IconChange | null => {
    if (!iconTouched) {
      return { kind: 'keep' };
    }
    if (mode === 'default') {
      return { kind: 'default' };
    }
    if (mode === 'emoji') {
      if (!emoji.trim()) {
        setIconError('Укажите эмодзи');
        return null;
      }
      return { kind: 'emoji', emoji: emoji.trim() };
    }
    if (!file) {
      setIconError((current) => current || 'Выберите файл иконки');
      return null;
    }
    return { kind: 'file', file };
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!title.trim()) {
      setTitleError('Заголовок задачи обязателен');
      return;
    }
    setTitleError('');
    if (needsWorkspace && !workspaceId) {
      setWorkspaceError('Выберите рабочую область');
      return;
    }
    setWorkspaceError('');
    const icon = buildIcon();
    if (icon) {
      onSubmit({
        title: title.trim(),
        description,
        aiExecution,
        aiCheck,
        solution,
        dueDate: inputToDueDate(dueDate),
        icon,
        workspaceId: task ? undefined : workspaceId || undefined,
      });
    }
  };

  const preview =
    mode === 'emoji' && emoji
      ? { iconType: 'EMOJI' as const, iconEmoji: emoji, iconUrl: null, aiExecution }
      : mode === 'default' && iconTouched
        ? { iconType: 'DEFAULT' as const, iconEmoji: null, iconUrl: null, aiExecution }
        : { iconType: task?.iconType ?? ('DEFAULT' as const), iconEmoji: task?.iconEmoji, iconUrl: task?.iconUrl, aiExecution };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      {needsWorkspace && (
        <label className="field">
          <span className="field__label">Рабочая область</span>
          <select
            className="input"
            value={workspaceId}
            onChange={(event) => {
              setChosenWorkspaceId(event.target.value);
              setWorkspaceError('');
            }}
          >
            <option value="" disabled>
              Выберите область
            </option>
            {(workspaces ?? []).map((item) => (
              <option key={item.id} value={item.id}>
                {item.code} — {item.name}
              </option>
            ))}
          </select>
          {workspaceError && (
            <span className="field__error" role="alert">
              {workspaceError}
            </span>
          )}
        </label>
      )}
      <label className="field">
        <span className="field__label">Название</span>
        <input
          className="input"
          value={title}
          maxLength={200}
          onChange={(event) => setTitle(event.target.value)}
          aria-invalid={Boolean(titleError)}
          aria-describedby={titleError ? 'title-error' : undefined}
          autoFocus
        />
        {titleError && (
          <span id="title-error" className="field__error" role="alert">
            {titleError}
          </span>
        )}
      </label>
      <label className="field">
        <span className="field__label">Описание</span>
        <textarea
          className="input"
          rows={4}
          value={description}
          onChange={(event) => setDescription(event.target.value)}
        />
      </label>
      <label className="field">
        <span className="field__label">Решение (Markdown)</span>
        <textarea
          className="input"
          rows={5}
          value={solution}
          onChange={(event) => setSolution(event.target.value)}
        />
      </label>
      <label className="field">
        <span className="field__label">Дедлайн</span>
        <input className="input" type="date" value={dueDate} onChange={(event) => setDueDate(event.target.value)} />
      </label>
      <label className="check">
        <input type="checkbox" checked={aiExecution} onChange={(event) => setAiExecutionOverride(event.target.checked)} />
        <span>AI исполнение</span>
      </label>
      <label className="check">
        <input
          type="checkbox"
          checked={aiCheck}
          disabled={!aiExecution}
          onChange={(event) => setAiCheckOverride(event.target.checked)}
        />
        <span>AI-Review</span>
      </label>
      <fieldset className="field icon-editor">
        <legend className="field__label">Иконка</legend>
        <div className="icon-editor__row">
          <TaskIcon task={preview} size="lg" />
          <div className="segmented" role="group" aria-label="Тип иконки">
            {MODES.map((item) => (
              <button
                key={item.mode}
                type="button"
                className={`segmented__item${mode === item.mode ? ' is-active' : ''}`}
                aria-pressed={mode === item.mode}
                onClick={() => chooseMode(item.mode)}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
        {mode === 'emoji' && (
          <div className="icon-editor__emoji">
            <input
              className="input"
              aria-label="Эмодзи"
              value={emoji}
              maxLength={8}
              onChange={(event) => changeEmoji(event.target.value)}
            />
            {EMOJI_PRESETS.map((item) => (
              <button
                key={item}
                type="button"
                className="emoji-btn"
                aria-label={`Эмодзи ${item}`}
                onClick={() => changeEmoji(item)}
              >
                {item}
              </button>
            ))}
          </div>
        )}
        {mode === 'file' && (
          <div className="icon-editor__file">
            <input
              type="file"
              aria-label="Файл иконки"
              accept={ICON_TYPES.join(',')}
              onChange={(event) => chooseFile(event.target.files?.[0] ?? null)}
            />
            <span className="field__hint">png, jpg, webp или svg, до 1 МБ</span>
          </div>
        )}
        {iconError && (
          <span className="field__error" role="alert">
            {iconError}
          </span>
        )}
      </fieldset>
      <div className="dialog__actions">
        <button type="button" className="btn btn--ghost" onClick={onCancel} disabled={busy}>
          Отмена
        </button>
        <button type="submit" className="btn btn--primary" disabled={busy}>
          Сохранить
        </button>
      </div>
    </form>
  );
}
