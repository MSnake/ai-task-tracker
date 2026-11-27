import { useState } from 'react';

import type { Workspace } from './api/types';
import { AgentRunButton } from './components/AgentRunButton';
import { AgentRunsButton } from './components/AgentRunsButton';
import { AgentRunsPage } from './components/AgentRunsPage';
import { Board } from './components/Board';
import { CreateTaskModal } from './components/CreateTaskModal';
import { TaskModal } from './components/TaskModal';
import { WorkspacesPage } from './components/WorkspacesPage';
import { ALL_WORKSPACES, WorkspaceSidebar } from './components/WorkspaceSidebar';
import { useActiveAgentRunCount, useRunAgent, useRunAgents, useTasks, useWorkspaces } from './hooks';

type View = 'board' | 'runs' | 'workspaces';

const WORKSPACE_PARAM = 'workspace';

function readWorkspaceParam(): string | null {
  return new URLSearchParams(window.location.search).get(WORKSPACE_PARAM);
}

/**
 * Выбранная доска: код области из адреса, иначе область по умолчанию, иначе «Все задачи». Пока области не загружены,
 * показывается общая доска.
 */
function resolveSelected(param: string | null, workspaces: Workspace[] | undefined): string {
  if (!workspaces) {
    return ALL_WORKSPACES;
  }
  if (param?.toLowerCase() === ALL_WORKSPACES) {
    return ALL_WORKSPACES;
  }
  const requested = workspaces.find((workspace) => workspace.code.toLowerCase() === param?.toLowerCase());
  return (requested ?? workspaces.find((workspace) => workspace.isDefault))?.code ?? ALL_WORKSPACES;
}

/** Главная страница: боковая панель областей, доска с панелью действий либо страница «Запуски агентов». */
export function App() {
  const { data, isLoading, isError, refetch } = useTasks();
  const { data: workspaces } = useWorkspaces();
  const runAgent = useRunAgent();
  const runAgents = useRunAgents();
  const activeRuns = useActiveAgentRunCount();
  const [view, setView] = useState<View>('board');
  const [openId, setOpenId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const [param, setParam] = useState<string | null>(readWorkspaceParam);

  const selected = resolveSelected(param, workspaces);
  const current = workspaces?.find((workspace) => workspace.code === selected);
  const tasks = (data ?? []).filter((task) => selected === ALL_WORKSPACES || task.workspaceCode === selected);

  const select = (code: string) => {
    setParam(code);
    window.history.replaceState(null, '', `?${WORKSPACE_PARAM}=${encodeURIComponent(code)}`);
  };

  if (view === 'workspaces') {
    return (
      <div className="app">
        <WorkspacesPage onBack={() => setView('board')} />
      </div>
    );
  }

  if (view === 'runs') {
    return (
      <div className="app">
        <AgentRunsPage onBack={() => setView('board')} />
      </div>
    );
  }

  return (
    <div className="app">
      <div className="app__body">
        <WorkspaceSidebar
          workspaces={workspaces ?? []}
          tasks={data ?? []}
          selected={selected}
          onSelect={select}
          onManage={() => setView('workspaces')}
        />
        <div className="app__main">
          <header className="app__header">
            <button type="button" className="btn btn--primary" onClick={() => setCreating(true)}>
              Добавить задачу
            </button>
            <AgentRunButton
              label={selected === ALL_WORKSPACES ? 'Запустить агентов для всех задач' : `Запустить агентов для задач области ${selected}`}
              busy={runAgents.isPending}
              onRun={() => runAgents.mutate(selected === ALL_WORKSPACES ? undefined : selected)}
            />
            <AgentRunsButton activeCount={activeRuns} onClick={() => setView('runs')} />
            <h2 className="app__title">{current?.name ?? 'Все задачи'}</h2>
          </header>
          {isError && (
            <div className="banner" role="alert">
              Не удалось загрузить задачи
              <button type="button" className="btn btn--ghost" onClick={() => refetch()}>
                Повторить
              </button>
            </div>
          )}
          <Board
            tasks={tasks}
            loading={isLoading}
            onOpen={setOpenId}
            onRunAgent={(id) => runAgent.mutate(id)}
            showWorkspace={selected === ALL_WORKSPACES}
          />
        </div>
      </div>
      {openId && <TaskModal key={openId} taskId={openId} onClose={() => setOpenId(null)} />}
      {creating && <CreateTaskModal workspace={current} onClose={() => setCreating(false)} />}
    </div>
  );
}
