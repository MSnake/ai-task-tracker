import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { App } from './App';
import { ToastProvider } from './components/Toast';
import { makeTask, makeWorkspace } from './test/fixtures';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

const workspaces = [
  makeWorkspace({ id: 'w1', code: 'TEAM', name: 'Команда разработки', isDefault: true, tasksCount: 1 }),
  makeWorkspace({ id: 'w2', code: 'TEAMCVSI', name: 'Команда CVSI', tasksCount: 1 }),
];
const tasks = [
  makeTask({ id: 't1', title: 'Задача команды', key: 'TEAM-1', workspaceId: 'w1', workspaceCode: 'TEAM' }),
  makeTask({ id: 't2', title: 'Задача CVSI', key: 'TEAMCVSI-1', workspaceId: 'w2', workspaceCode: 'TEAMCVSI' }),
];

function renderApp(url = '/') {
  window.history.replaceState(null, '', url);
  vi.stubGlobal(
    'fetch',
    vi.fn((requestUrl: string) => {
      if (requestUrl.startsWith('/api/v1/workspace')) {
        return json(workspaces);
      }
      if (requestUrl.startsWith('/api/v1/task')) {
        return json(tasks);
      }
      return json([]);
    }),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <App />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

afterEach(() => window.history.replaceState(null, '', '/'));

describe('App: рабочие области', () => {
  it('без параметра открывается область по умолчанию и показывает только её задачи', async () => {
    renderApp('/');

    expect(await screen.findByText('Задача команды')).toBeInTheDocument();
    expect(screen.queryByText('Задача CVSI')).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Команда разработки' })).toBeInTheDocument();
  });

  it('параметр ?workspace= выбирает область', async () => {
    renderApp('/?workspace=TEAMCVSI');

    expect(await screen.findByText('Задача CVSI')).toBeInTheDocument();
    expect(screen.queryByText('Задача команды')).not.toBeInTheDocument();
  });

  it('неизвестный код в адресе заменяется областью по умолчанию', async () => {
    renderApp('/?workspace=NOPE');

    expect(await screen.findByText('Задача команды')).toBeInTheDocument();
    expect(screen.queryByText('Задача CVSI')).not.toBeInTheDocument();
  });

  it('«Все задачи» показывает задачи всех областей и пишет выбор в адрес', async () => {
    renderApp('/');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /Все задачи/ }));

    expect(await screen.findByText('Задача CVSI')).toBeInTheDocument();
    expect(screen.getByText('Задача команды')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Все задачи' })).toBeInTheDocument();
    expect(window.location.search).toBe('?workspace=all');
  });

  it('выбор области в панели меняет доску и адрес', async () => {
    renderApp('/?workspace=all');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /TEAMCVSI/ }));

    await waitFor(() => expect(screen.queryByText('Задача команды')).not.toBeInTheDocument());
    expect(screen.getByText('Задача CVSI')).toBeInTheDocument();
    expect(window.location.search).toBe('?workspace=TEAMCVSI');
  });

  it('«Управление областями» открывает экран областей, «Доска» возвращает', async () => {
    renderApp('/');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /Управление областями/ }));

    expect(await screen.findByRole('heading', { name: 'Рабочие области', level: 1 })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Добавить задачу' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Вернуться к доске' }));

    expect(await screen.findByRole('button', { name: 'Добавить задачу' })).toBeInTheDocument();
  });
});
