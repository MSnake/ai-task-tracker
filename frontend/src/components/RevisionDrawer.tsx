import { useDroppable } from '@dnd-kit/core';
import { useEffect, useState } from 'react';

import type { Task } from '../api/types';
import { TaskCard } from './TaskCard';

export const REVISION_STORAGE_KEY = 'revisionOpen';

interface Props {
  tasks: Task[];
  onOpen: (id: string) => void;
  onRunAgent?: (id: string) => void;
  reviewingIds?: ReadonlySet<string>;
}

/** Закреплённая справа панель «Revision» со шторкой: открывается и скрывается кликом по язычку. */
export function RevisionDrawer({ tasks, onOpen, onRunAgent, reviewingIds }: Props) {
  const [open, setOpen] = useState(() => localStorage.getItem(REVISION_STORAGE_KEY) === 'true');
  const { setNodeRef, isOver } = useDroppable({ id: 'REVISION' });

  useEffect(() => {
    localStorage.setItem(REVISION_STORAGE_KEY, String(open));
  }, [open]);

  return (
    <aside
      ref={setNodeRef}
      className={`revision${open ? ' revision--open' : ''}${isOver ? ' revision--over' : ''}`}
      aria-label="Панель Revision"
      data-testid="revision-panel"
    >
      <button
        type="button"
        className="revision__tab"
        aria-expanded={open}
        aria-controls="revision-content"
        aria-label={open ? 'Скрыть панель Revision' : 'Показать панель Revision'}
        onClick={() => setOpen((value) => !value)}
      >
        <span className="revision__tab-text">Revision</span>
        {tasks.length > 0 && <span className="revision__badge">{tasks.length}</span>}
      </button>
      <div id="revision-content" className="revision__content" aria-hidden={!open}>
        <h2 className="revision__title">Ожидают ответа</h2>
        <div className="revision__list">
          {tasks.length === 0 && <div className="revision__empty">Нет задач</div>}
          {tasks.map((task) => (
            <TaskCard
              key={task.id}
              task={task}
              onOpen={onOpen}
              onRunAgent={onRunAgent}
              showQuestions
              reviewing={reviewingIds?.has(task.id)}
            />
          ))}
        </div>
      </div>
    </aside>
  );
}
