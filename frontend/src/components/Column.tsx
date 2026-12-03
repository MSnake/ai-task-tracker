import { useDroppable } from '@dnd-kit/core';

import type { Task, TaskStatus } from '../api/types';
import { TaskCard } from './TaskCard';

interface Props {
  status: TaskStatus;
  title: string;
  tasks: Task[];
  loading?: boolean;
  onOpen: (id: string) => void;
  onRunAgent?: (id: string) => void;
  showWorkspace?: boolean;
  /** Задачи, у которых сейчас идёт проверка AI-Reviewer. */
  reviewingIds?: ReadonlySet<string>;
}

/** Колонка доски со счётчиком; принимает перетаскиваемые карточки. */
export function Column({ status, title, tasks, loading = false, onOpen, onRunAgent, showWorkspace = false, reviewingIds }: Props) {
  const { setNodeRef, isOver } = useDroppable({ id: status });

  return (
    <section
      ref={setNodeRef}
      className={`column${isOver ? ' column--over' : ''}`}
      aria-label={`Колонка ${title}`}
      data-testid={`column-${status}`}
    >
      <header className="column__header">
        <h2 className="column__title">{title}</h2>
        <span className="column__count" aria-label="Количество задач">
          {tasks.length}
        </span>
      </header>
      <div className="column__list">
        {loading && (
          <>
            <div className="skeleton" />
            <div className="skeleton" />
          </>
        )}
        {!loading && tasks.length === 0 && <div className="column__empty">Нет задач</div>}
        {!loading &&
          tasks.map((task) => (
            <TaskCard
              key={task.id}
              task={task}
              onOpen={onOpen}
              onRunAgent={onRunAgent}
              showWorkspace={showWorkspace}
              reviewing={reviewingIds?.has(task.id)}
            />
          ))}
      </div>
    </section>
  );
}
