import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { vi } from 'vitest';

import { ToastProvider } from './components/Toast';
import {
  TASKS_KEY,
  useActiveAgentRunCount,
  useAgentRunLog,
  useDispatcherStatus,
  useMoveTask,
  useStopAgentRun,
  useStopAllAgentRuns,
} from './hooks';
import { makeRun, makeTask } from './test/fixtures';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

function wrapper({ children }: { children: ReactNode }) {
  return (
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>{children}</ToastProvider>
    </QueryClientProvider>
  );
}

describe('hooks: запуски агентов', () => {
  it('useActiveAgentRunCount считает активные запуски запросом active=true', async () => {
    const fetchMock = vi.fn(() => json([makeRun(), makeRun({ id: 'r2' })]));
    vi.stubGlobal('fetch', fetchMock);

    const { result } = renderHook(() => useActiveAgentRunCount(), { wrapper });

    await waitFor(() => expect(result.current).toBe(2));
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run?active=true', undefined);
  });

  it('useStopAgentRun показывает сообщение сервера при ошибке', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Агент уже не работает' }, 409)));
    const { result } = renderHook(() => useStopAgentRun(), { wrapper });

    await act(async () => {
      result.current.mutate('r1');
    });

    expect(await screen.findByText('Агент уже не работает')).toBeInTheDocument();
  });

  it('useStopAllAgentRuns показывает сообщение сервера при ошибке', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Не удалось остановить' }, 500)));
    const { result } = renderHook(() => useStopAllAgentRuns(), { wrapper });

    await act(async () => {
      result.current.mutate();
    });

    expect(await screen.findByText('Не удалось остановить')).toBeInTheDocument();
  });

  it('useDispatcherStatus запрашивает состояние диспетчера', async () => {
    const fetchMock = vi.fn(() => json({ enabled: true, interval: 'PT30S', lastTickAt: null }));
    vi.stubGlobal('fetch', fetchMock);

    const { result } = renderHook(() => useDispatcherStatus(), { wrapper });

    await waitFor(() => expect(result.current.data?.enabled).toBe(true));
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/dispatcher', undefined);
  });

  it('useAgentRunLog не делает запрос без выбранного запуска', async () => {
    const fetchMock = vi.fn(() => Promise.resolve(new Response('', { status: 200 })));
    vi.stubGlobal('fetch', fetchMock);

    renderHook(() => useAgentRunLog(null, false), { wrapper });

    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('useAgentRunLog загружает текст лога выбранного запуска', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('вывод', { status: 200 }))));

    const { result } = renderHook(() => useAgentRunLog('r1', false), { wrapper });

    await waitFor(() => expect(result.current.data).toBe('вывод'));
  });
});

describe('hooks: перенос задачи', () => {
  it('useMoveTask при отказе сервера (задача с AI-Review в Done) откатывает карточку и показывает сообщение', async () => {
    const message = 'У задачи включён AI-Review: в Done её переводит только AI-Reviewer. Чтобы закрыть вручную, снимите галочку AI-Review';
    vi.stubGlobal('fetch', vi.fn(() => json({ message }, 409)));
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    client.setQueryData(TASKS_KEY, [makeTask({ status: 'CHECKING', aiCheck: true })]);
    const { result } = renderHook(() => useMoveTask(), {
      wrapper: ({ children }: { children: ReactNode }) => (
        <QueryClientProvider client={client}>
          <ToastProvider>{children}</ToastProvider>
        </QueryClientProvider>
      ),
    });

    await act(async () => {
      result.current.mutate({ id: 't1', status: 'DONE' });
    });

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(client.getQueryData<{ status: string }[]>(TASKS_KEY)?.[0].status).toBe('CHECKING');
  });
});
