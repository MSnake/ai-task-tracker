import { useState } from 'react';

import { AgentRunButton } from './components/AgentRunButton';
import { AgentRunsButton } from './components/AgentRunsButton';
import { AgentRunsPage } from './components/AgentRunsPage';
import { Board } from './components/Board';
import { CreateTaskModal } from './components/CreateTaskModal';
import { TaskModal } from './components/TaskModal';
import { useActiveAgentRunCount, useRunAgent, useRunAgents, useTasks } from './hooks';

type View = 'board' | 'runs';

/** Главная страница: доска с панелью действий либо страница «Запуски агентов». */
export function App() {
  const { data, isLoading, isError, refetch } = useTasks();
  const runAgent = useRunAgent();
  const runAgents = useRunAgents();
  const activeRuns = useActiveAgentRunCount();
  const [view, setView] = useState<View>('board');
  const [openId, setOpenId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  if (view === 'runs') {
    return (
      <div className="app">
        <AgentRunsPage onBack={() => setView('board')} />
      </div>
    );
  }

  return (
    <div className="app">
      <header className="app__header">
        <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
          Добавить задачу
        </button>
        <AgentRunButton
          label="Запустить агента для задач без метки Manual"
          busy={runAgents.isPending}
          onRun={() => runAgents.mutate(undefined)}
        />
        <AgentRunsButton activeCount={activeRuns} onClick={() => setView('runs')} />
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
