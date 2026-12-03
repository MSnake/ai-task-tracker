import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeRun } from '../test/fixtures';
import { AgentRunLog } from './AgentRunLog';
import { ToastProvider } from './Toast';

function setup(run = makeRun(), onClose = vi.fn()) {
  const fetchMock = vi.fn((_url: string, init?: RequestInit) =>
    init?.method === 'POST'
      ? Promise.resolve(new Response(JSON.stringify({ ...run, status: 'STOPPED', active: false }), { status: 200 }))
      : Promise.resolve(new Response('строка 1\nстрока 2', { status: 200 })),
  );
  vi.stubGlobal('fetch', fetchMock);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <AgentRunLog run={run} onClose={onClose} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return { fetchMock, onClose };
}

describe('AgentRunLog', () => {
  it('показывает метаданные запуска и текст лога', async () => {
    setup();

    expect(await screen.findByText(/строка 1/)).toBeInTheDocument();
    expect(screen.getByText('Подготовить отчёт')).toBeInTheDocument();
    expect(screen.getByText('host-a:8080')).toBeInTheDocument();
    expect(screen.getByText('4242')).toBeInTheDocument();
    expect(screen.getByText('logs/agent/agent-t1.log')).toBeInTheDocument();
  });

  it('показывает тип запуска и вердикт проверки', async () => {
    setup(makeRun({ kind: 'REVIEW', status: 'SUCCESS', active: false, exitCode: 0, reviewApproved: false }));

    expect(await screen.findByText(/строка 1/)).toBeInTheDocument();
    expect(screen.getByText('AI-Review')).toBeInTheDocument();
    expect(screen.getByText('замечания')).toBeInTheDocument();
  });

  it('у активного запуска есть кнопка «Остановить» с подтверждением', async () => {
    const { fetchMock } = setup();
    await screen.findByText(/строка 1/);

    await userEvent.click(screen.getByRole('button', { name: 'Остановить' }));
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Остановить' }));

    await waitFor(() =>
      expect(fetchMock.mock.calls.map((call) => call[0])).toContain('/api/v1/agent/run/r1/stop'),
    );
  });

  it('у завершённого запуска кнопки остановки нет', async () => {
    setup(makeRun({ status: 'SUCCESS', active: false, exitCode: 0 }));
    await screen.findByText(/строка 1/);

    expect(screen.queryByRole('button', { name: 'Остановить' })).not.toBeInTheDocument();
  });

  it('при запрошенной остановке кнопка «Остановить» отключена', async () => {
    setup(makeRun({ stopRequested: true }));
    await screen.findByText(/строка 1/);

    expect(screen.getByRole('button', { name: 'Остановить' })).toBeDisabled();
  });

  it('кнопка закрытия вызывает onClose', async () => {
    const { onClose } = setup();

    await userEvent.click(screen.getByRole('button', { name: 'Закрыть лог' }));

    expect(onClose).toHaveBeenCalled();
  });

  it('при повторе в шапке показывается «Попытка: N из M»', async () => {
    setup(makeRun({ attempt: 2, maxAttempts: 3 }));
    await screen.findByText(/строка 1/);

    expect(screen.getByText(/Попытка:/)).toHaveTextContent('Попытка: 2 из 3');
  });

  it('у первой попытки пункта «Попытка» нет', async () => {
    setup(makeRun({ attempt: 1, maxAttempts: 3 }));
    await screen.findByText(/строка 1/);

    expect(screen.queryByText(/Попытка:/)).not.toBeInTheDocument();
  });
});
