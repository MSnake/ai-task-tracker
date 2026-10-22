import { useState } from 'react';

import { AgentRunButton } from './components/AgentRunButton';
import { Board } from './components/Board';
import { CreateTaskModal } from './components/CreateTaskModal';
import { TaskModal } from './components/TaskModal';
import { useRunAgent, useTasks } from './hooks';

/** Главная страница: панель действий над доской и сама доска. */
export function App() {
  const { data, isLoading, isError, refetch } = useTasks();
  const runAgent = useRunAgent();
  const [openId, setOpenId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  return (
    <div className="app">
      <header className="app__header">
        <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
          Добавить задачу
        </button>
        <AgentRunButton
          label="Запустить агента для задач без метки Manual"
          busy={runAgent.isPending}
          onRun={() => runAgent.mutate(undefined)}
        />
      </header>
      {isError && (
        <div className="banner" role="alert">
          Не удалось загрузить задачи
          <button type="button" className="btn btn--ghost" onClick={() => refetch()}>
            Повторить
          </button>
        </div>
      )}
      <Board tasks={data ?? []} loading={isLoading} onOpen={setOpenId} onRunAgent={(id) => runAgent.mutate(id)} />
      {openId && <TaskModal key={openId} taskId={openId} onClose={() => setOpenId(null)} />}
      {creating && <CreateTaskModal onClose={() => setCreating(false)} />}
    </div>
  );
}
