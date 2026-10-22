import { useState } from 'react';

import { Board } from './components/Board';
import { CreateTaskModal } from './components/CreateTaskModal';
import { TaskModal } from './components/TaskModal';
import { useTasks } from './hooks';

/** Главная страница: доска задач с кнопкой добавления. */
export function App() {
  const { data, isLoading, isError, refetch } = useTasks();
  const [openId, setOpenId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  return (
    <div className="app">
      <header className="app__header">
        <h1 className="app__title">Трекер задач для ИИ-агентов</h1>
        <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
          Добавить
        </button>
      </header>
      {isError && (
        <div className="banner" role="alert">
          Не удалось загрузить задачи
          <button type="button" className="btn btn--ghost" onClick={() => refetch()}>
            Повторить
          </button>
        </div>
      )}
      <Board tasks={data ?? []} loading={isLoading} onOpen={setOpenId} />
      {openId && <TaskModal key={openId} taskId={openId} onClose={() => setOpenId(null)} />}
      {creating && <CreateTaskModal onClose={() => setCreating(false)} />}
    </div>
  );
}
