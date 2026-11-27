import { DndContext, DragOverlay, PointerSensor, useSensor, useSensors } from '@dnd-kit/core';
import type { DragEndEvent, DragStartEvent } from '@dnd-kit/core';
import { useState } from 'react';

import { BOARD_STATUSES } from '../api/types';
import type { Task, TaskStatus } from '../api/types';
import { useMoveTask } from '../hooks';
import { Column } from './Column';
import { RevisionDrawer } from './RevisionDrawer';
import { TaskCard } from './TaskCard';

interface Props {
  tasks: Task[];
  loading?: boolean;
  onOpen: (id: string) => void;
  onRunAgent?: (id: string) => void;
  /** Показывать метку рабочей области на карточках (общая доска). */
  showWorkspace?: boolean;
}

const ALL_STATUSES: TaskStatus[] = [...BOARD_STATUSES.map((item) => item.status), 'REVISION'];

/** Доска: пять колонок и панель Revision; карточки переносятся в любую колонку. */
export function Board({ tasks, loading = false, onOpen, onRunAgent, showWorkspace = false }: Props) {
  const move = useMoveTask();
  const [activeId, setActiveId] = useState<string | null>(null);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }));

  const handleDragStart = (event: DragStartEvent) => setActiveId(String(event.active.id));

  const handleDragEnd = (event: DragEndEvent) => {
    setActiveId(null);
    const target = event.over?.id as TaskStatus | undefined;
    const task = tasks.find((item) => item.id === event.active.id);
    if (task && target && ALL_STATUSES.includes(target) && task.status !== target) {
      move.mutate({ id: task.id, status: target });
    }
  };

  const activeTask = tasks.find((task) => task.id === activeId);

  return (
    <DndContext
      sensors={sensors}
      onDragStart={handleDragStart}
      onDragEnd={handleDragEnd}
      onDragCancel={() => setActiveId(null)}
    >
      <div className="board">
        {BOARD_STATUSES.map(({ status, title }) => (
          <Column
            key={status}
            status={status}
            title={title}
            loading={loading}
            tasks={tasks.filter((task) => task.status === status)}
            onOpen={onOpen}
            onRunAgent={onRunAgent}
            showWorkspace={showWorkspace}
          />
        ))}
      </div>
      <RevisionDrawer
        tasks={tasks.filter((task) => task.status === 'REVISION')}
        onOpen={onOpen}
        onRunAgent={onRunAgent}
      />
      <DragOverlay>{activeTask ? <TaskCard task={activeTask} onOpen={onOpen} overlay /> : null}</DragOverlay>
    </DndContext>
  );
}
