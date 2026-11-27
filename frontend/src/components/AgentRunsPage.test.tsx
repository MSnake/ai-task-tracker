import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeRun } from '../test/fixtures';
import { AgentRunsPage } from './AgentRunsPage';
import { ToastProvider } from './Toast';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

const runs = [
  makeRun({ taskKey: 'TEAM-1', directoryPath: 'workspaces/TEAM/TEAM-1' }),
  makeRun({ id: 'r2', taskId: 't2', taskTitle: 'Исправить валидацию', stopRequested: true }),
  makeRun({ id: 'r3', status: 'SUCCESS', active: false, exitCode: 0, taskId: null, taskTitle: null,
    finishedAt: '2026-11-26T18:10:00Z' }),
  makeRun({ id: 'r4', taskId: 't4', taskTitle: 'Обновить README', status: 'FAILED', active: false, exitCode: 1,
    finishedAt: '2026-11-26T18:03:00Z' }),
];

function setup(onBack = vi.fn()) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url.endsWith('/log')) {
      return Promise.resolve(new Response('вывод агента', { status: 200 }));
    }
    if (init?.method === 'POST') {
      return json({ ...runs[0], status: 'STOPPED', active: false });
    }
    return json(runs);
  });
  vi.stubGlobal('fetch', fetchMock);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <AgentRunsPage onBack={onBack} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return { fetchMock, onBack };
}

const calls = (fetchMock: ReturnType<typeof vi.fn>) => fetchMock.mock.calls.map((call) => call[0] as string);

describe('AgentRunsPage', () => {
  it('показывает группы «Активные» и «Завершённые» и все строки', async () => {
    setup();

    expect(await screen.findByText('Подготовить отчёт')).toBeInTheDocument();
    const groups = screen.getAllByRole('row').filter((row) => row.classList.contains('runs-sep'));
    expect(groups.map((row) => row.textContent)).toEqual(['Активные', 'Завершённые']);
    expect(screen.getByText('Исправить валидацию')).toBeInTheDocument();
    expect(screen.getByText('Обновить README')).toBeInTheDocument();
    expect(screen.getByText('Все задачи без метки Manual')).toBeInTheDocument();
  });

  it('показывает код выхода под статусом завершённых запусков', async () => {
    setup();

    expect(await screen.findByText('код 0')).toBeInTheDocument();
    expect(screen.getByText('код 1')).toBeInTheDocument();
  });

  it('иконка остановки есть только у активных; при запрошенной остановке она отключена', async () => {
    setup();
    await screen.findByText('Подготовить отчёт');

    const stops = screen.getAllByRole('button', { name: 'Остановить агента' });
    expect(stops).toHaveLength(2);
    expect(stops[0]).toBeEnabled();
    expect(stops[1]).toBeDisabled();
    expect(stops[1]).toHaveAttribute('title', 'Остановка запрошена');
  });

  it('остановка требует подтверждения и отправляет POST, не открывая лог', async () => {
    const { fetchMock } = setup();
    await screen.findByText('Подготовить отчёт');

    await userEvent.click(screen.getAllByRole('button', { name: 'Остановить агента' })[0]);
    const dialog = screen.getByRole('alertdialog', { name: 'Остановить агента?' });
    await userEvent.click(within(dialog).getByRole('button', { name: 'Остановить' }));

    await waitFor(() => expect(calls(fetchMock)).toContain('/api/v1/agent/run/r1/stop'));
    expect(calls(fetchMock).some((url) => url.endsWith('/log'))).toBe(false);
  });

  it('отмена подтверждения не отправляет запрос остановки', async () => {
    const { fetchMock } = setup();
    await screen.findByText('Подготовить отчёт');

    await userEvent.click(screen.getAllByRole('button', { name: 'Остановить агента' })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Отмена' }));

    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(calls(fetchMock).some((url) => url.endsWith('/stop'))).toBe(false);
  });

  it('клик по строке открывает лог запуска', async () => {
    const { fetchMock } = setup();

    await userEvent.click(await screen.findByText('Обновить README'));

    expect(await screen.findByText('вывод агента')).toBeInTheDocument();
    expect(calls(fetchMock)).toContain('/api/v1/agent/run/r4/log');
  });

  it('фильтр «Активные» запрашивает active=true', async () => {
    const { fetchMock } = setup();
    await screen.findByText('Подготовить отчёт');

    await userEvent.click(screen.getByRole('button', { name: 'Активные' }));

    await waitFor(() => expect(calls(fetchMock)).toContain('/api/v1/agent/run?active=true'));
  });

  it('фильтр «Ошибки» запрашивает status=FAILED', async () => {
    const { fetchMock } = setup();
    await screen.findByText('Подготовить отчёт');

    await userEvent.click(screen.getByRole('button', { name: 'Ошибки' }));

    await waitFor(() => expect(calls(fetchMock)).toContain('/api/v1/agent/run?status=FAILED'));
  });

  it('кнопка «← Доска» возвращает на доску', async () => {
    const { onBack } = setup();

    await userEvent.click(screen.getByRole('button', { name: 'Вернуться к доске' }));

    expect(onBack).toHaveBeenCalled();
  });

  it('при пустом списке показывает «Запусков пока нет»', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json([])));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ToastProvider>
          <AgentRunsPage onBack={() => undefined} />
        </ToastProvider>
      </QueryClientProvider>,
    );

    expect(await screen.findByText('Запусков пока нет')).toBeInTheDocument();
  });

  it('показывает ключ задачи в таблице и каталог задачи в панели лога', async () => {
    setup();

    expect(await screen.findByText('TEAM-1')).toHaveClass('runs-table__key');
    await userEvent.setup().click(screen.getAllByText('Подготовить отчёт')[0]);

    expect(await screen.findByText('workspaces/TEAM/TEAM-1')).toBeInTheDocument();
  });
});
