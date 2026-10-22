import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { App } from './App';
import { ToastProvider } from './components/Toast';

function renderApp(fetchMock: ReturnType<typeof vi.fn>) {
  vi.stubGlobal('fetch', fetchMock);
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <App />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

const RUN_ALL = 'Запустить агента для задач без метки Manual';

describe('App', () => {
  it('не показывает заголовок страницы, кнопка «Добавить задачу» стоит первой слева', () => {
    renderApp(vi.fn(() => json([])));

    expect(screen.queryByText('Трекер задач для ИИ-агентов')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { level: 1 })).not.toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'Добавить задачу' });
    expect(button.parentElement?.firstElementChild).toBe(button);
  });

  it('кнопка с картинкой над доской запускает агента для всех задач без Manual', async () => {
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      init?.method === 'POST'
        ? json({ pid: 1, startedAt: '2026-10-22T10:00:00Z', logFile: 'a.log' }, 202)
        : json([]),
    );
    renderApp(fetchMock);

    await userEvent.setup().click(screen.getByRole('button', { name: RUN_ALL }));

    await waitFor(() =>
      expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run', expect.objectContaining({ method: 'POST' })),
    );
    expect(await screen.findByText('Агент запущен для задач без метки Manual')).toBeInTheDocument();
  });

  it('показывает сообщение сервера, если агент не запущен', async () => {
    const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
      init?.method === 'POST' ? json({ error: 'X', message: 'Агент уже запущен и ещё работает' }, 409) : json([]),
    );
    renderApp(fetchMock);

    await userEvent.setup().click(screen.getByRole('button', { name: RUN_ALL }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Агент уже запущен и ещё работает');
  });
});
