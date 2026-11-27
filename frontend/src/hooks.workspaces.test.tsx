import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { vi } from 'vitest';

import { ToastProvider } from './components/Toast';
import { useDeleteWorkspace, useRunAgents, useSaveWorkspace, useWorkspaces } from './hooks';
import { makeWorkspace } from './test/fixtures';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

function wrapper({ children }: { children: ReactNode }) {
  return (
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>{children}</ToastProvider>
    </QueryClientProvider>
  );
}

const batch = (overrides: Record<string, unknown> = {}) => ({
  runs: [],
  eligible: 8,
  started: 3,
  failed: 0,
  skippedByLimit: 0,
  ...overrides,
});

describe('hooks: рабочие области', () => {
  it('useWorkspaces загружает список областей', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json([makeWorkspace()])));

    const { result } = renderHook(() => useWorkspaces(), { wrapper });

    await waitFor(() => expect(result.current.data).toHaveLength(1));
  });

  it('useSaveWorkspace после сохранения перечитывает области и задачи', async () => {
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      init?.method === 'POST' ? json(makeWorkspace(), 201) : json([]),
    );
    vi.stubGlobal('fetch', fetchMock);
    const { result } = renderHook(() => ({ list: useWorkspaces(), save: useSaveWorkspace() }), { wrapper });
    await waitFor(() => expect(result.current.list.isSuccess).toBe(true));
    fetchMock.mockClear();

    await act(async () => {
      result.current.save.mutate({ input: { code: 'TEAM', name: 'Команда' } });
    });

    await waitFor(() => expect(fetchMock.mock.calls.some(([url, init]) => url === '/api/v1/workspace' && !init)).toBe(true));
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/workspace', expect.objectContaining({ method: 'POST' }));
  });

  it('useSaveWorkspace с идентификатором отправляет PUT', async () => {
    const fetchMock = vi.fn(() => json(makeWorkspace()));
    vi.stubGlobal('fetch', fetchMock);
    const { result } = renderHook(() => useSaveWorkspace(), { wrapper });

    await act(async () => {
      result.current.mutate({ id: 'w1', input: { name: 'Новое' } });
    });

    await waitFor(() =>
      expect(fetchMock).toHaveBeenCalledWith('/api/v1/workspace/w1', expect.objectContaining({ method: 'PUT' })),
    );
  });

  it('useDeleteWorkspace показывает сообщение сервера при ошибке 409', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Нельзя удалить область, в которой есть задачи' }, 409)));
    const { result } = renderHook(() => useDeleteWorkspace(), { wrapper });

    await act(async () => {
      result.current.mutate('w1');
    });

    expect(await screen.findByText('Нельзя удалить область, в которой есть задачи')).toBeInTheDocument();
  });
});

describe('hooks: пакетный запуск агентов', () => {
  async function run(body: unknown, workspaceCode?: string) {
    const fetchMock = vi.fn(() => json(body));
    vi.stubGlobal('fetch', fetchMock);
    const { result } = renderHook(() => useRunAgents(), { wrapper });
    await act(async () => {
      result.current.mutate(workspaceCode);
    });
    return fetchMock;
  }

  it('сообщает, сколько агентов запущено из подходящих задач', async () => {
    const fetchMock = await run(batch(), 'TEAM');

    expect(await screen.findByRole('alert')).toHaveTextContent('Запущено агентов: 3 из 8');
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run?workspaceCode=TEAM', { method: 'POST' });
  });

  it('упоминает лимит, если часть задач не запущена из-за него', async () => {
    await run(batch({ started: 2, skippedByLimit: 6 }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Запущено агентов: 2 из 8');
    expect(screen.getByRole('alert')).toHaveTextContent('лимит');
  });

  it('упоминает задачи, которые не удалось запустить', async () => {
    await run(batch({ started: 2, failed: 1 }));

    expect(await screen.findByRole('alert')).toHaveTextContent('не удалось запустить: 1');
  });

  it('без подходящих задач сообщает «Нет задач для запуска»', async () => {
    await run(batch({ eligible: 0, started: 0 }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Нет задач для запуска');
  });

  it('показывает сообщение сервера при ошибке', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Запуск агентов отключён в настройках' }, 409)));
    const { result } = renderHook(() => useRunAgents(), { wrapper });

    await act(async () => {
      result.current.mutate(undefined);
    });

    expect(await screen.findByRole('alert')).toHaveTextContent('Запуск агентов отключён в настройках');
  });
});
