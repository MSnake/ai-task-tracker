import { useDraggable } from '@dnd-kit/core';
import type { KeyboardEvent } from 'react';

import type { Task } from '../api/types';
import { formatDate, formatDueDate, isOverdue } from '../utils/format';
import { AgentRunButton } from './AgentRunButton';
import { ModeBadge } from './ModeBadge';
import { TaskIcon } from './TaskIcon';

interface Props {
  task: Task;
  onOpen: (id: string) => void;
  /** Показывать число неотвеченных вопросов (панель Revision). */
  showQuestions?: boolean;
  overlay?: boolean;
  /** Запуск агента для задачи; кнопка показывается только у задач с AI-исполнением. */
  onRunAgent?: (id: string) => void;
  /** Показывать метку рабочей области рядом с ключом (общая доска «Все задачи»). */
  showWorkspace?: boolean;
}

/** Краткая карточка задачи на доске: иконка, ключ, название, дата заведения и дедлайн. */
export function TaskCard({ task, onOpen, showQuestions = false, overlay = false, onRunAgent, showWorkspace = false }: Props) {
  const { attributes, listeners, setNodeRef, isDragging } = useDraggable({ id: task.id, disabled: overlay });
  const overdue = isOverdue(task.dueDate);

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Enter') {
      onOpen(task.id);
    }
  };

  const unanswered = task.unansweredQuestionsCount ?? 0;

  return (
    <div
      ref={setNodeRef}
      {...attributes}
      {...listeners}
      className={`task-card${isDragging ? ' task-card--dragging' : ''}${overlay ? ' task-card--overlay' : ''}`}
      onClick={() => onOpen(task.id)}
      onKeyDown={handleKeyDown}
      aria-label={`Задача: ${task.title}`}
    >
      <TaskIcon task={task} />
      <div className="task-card__body">
        {task.key && (
          <div className="task-card__key">
            {task.key}
            {showWorkspace && task.workspaceCode && (
              <span className="ws-tag" title={`Рабочая область ${task.workspaceCode}`}>
                {task.workspaceCode}
              </span>
            )}
          </div>
        )}
        <div className="task-card__title">{task.title}</div>
        <ModeBadge aiExecution={task.aiExecution} />
        <div className="task-card__meta">Создана: {formatDate(task.createTime)}</div>
        {task.dueDate && (
          <div className={`task-card__meta task-card__due${overdue ? ' task-card__due--overdue' : ''}`}>
            Дедлайн: {formatDueDate(task.dueDate)}
          </div>
        )}
        {showQuestions && (
          <div className="task-card__questions">Неотвеченных вопросов: {unanswered}</div>
        )}
      </div>
      {onRunAgent && task.aiExecution !== false && !overlay && (
        <AgentRunButton label="Запустить агента для задачи" size="sm" onRun={() => onRunAgent(task.id)} />
      )}
    </div>
  );
}
