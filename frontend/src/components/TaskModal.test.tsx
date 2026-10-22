import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { AgentInfo } from '../api/types';
import { makeTask } from '../test/fixtures';
import { TaskModal } from './TaskModal';
import { ToastProvider } from './Toast';

const AGENTS: AgentInfo[] = [
  { id: 'pi', name: 'pi', isDefault: true },
  { id: 'codex', name: 'Codex', isDefault: false },
];

function jsonResponse(body: unknown, status = 200) {
  return Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));
}

function renderModal(task: ReturnType<typeof makeTask>, agents: AgentInfo[] = AGENTS) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/v1/agent') {
      return jsonResponse(agents);
    }
    if (url.endsWith('/agent/run')) {
      return jsonResponse({ taskId: task.id, pid: 1, startedAt: '2026-10-22T10:00:00Z', logFile: 'a.log' }, 202);
    }
    return jsonResponse(init?.method === 'PUT' ? { ...task, ...JSON.parse(String(init.body)) } : task);
  });
  vi.stubGlobal('fetch', fetchMock);
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <TaskModal taskId={task.id} onClose={() => undefined} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return fetchMock;
}

describe('TaskModal', () => {
  it('показывает решение в Markdown, вложения и метку исполнителя', async () => {
    renderModal(
      makeTask({
        manual: false,
        solution: '## Итог\n\nСмотрите [отчёт](https://example.com/r)',
        questions: [],
        artifacts: [
          { id: 'a1', taskId: 't1', type: 'FILE', name: 'report.docx', size: 10, url: '/dl', createTime: '2026-10-22T10:00:00Z' },
          { id: 'a2', taskId: 't1', type: 'LINK', name: 'Сайт', url: 'https://example.com/', createTime: '2026-10-22T10:00:00Z' },
        ],
      }),
    );

    expect(await screen.findByRole('heading', { level: 3, name: 'Решение' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: 'Итог' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'отчёт' })).toHaveAttribute('target', '_blank');
    expect(screen.getByRole('link', { name: 'report.docx' })).toHaveAttribute('download', 'report.docx');
    expect(screen.getByRole('link', { name: 'Сайт' })).toHaveAttribute('target', '_blank');
    expect(screen.getByRole('img', { name: 'AI' })).toBeInTheDocument();
  });

  it('без решения показывает подсказку', async () => {
    renderModal(makeTask({ solution: null, questions: [], artifacts: [] }));

    expect(await screen.findByText('Решение пока не заполнено')).toBeInTheDocument();
    expect(screen.getByText('Вложений пока нет')).toBeInTheDocument();
  });

  it('по умолчанию выбран pi, а выбор другого агента сохраняется в задаче', async () => {
    const fetchMock = renderModal(makeTask({ questions: [], artifacts: [] }));

    const select = await screen.findByRole('combobox', { name: 'Агент исполнения' });
    await waitFor(() => expect(select).toHaveValue('pi'));
    await userEvent.selectOptions(select, 'codex');

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ agent: 'codex' });
    });
  });

  it('показывает сохранённого в задаче агента', async () => {
    renderModal(makeTask({ agent: 'codex', questions: [], artifacts: [] }));

    const select = await screen.findByRole('combobox', { name: 'Агент исполнения' });
    await waitFor(() => expect(select).toHaveValue('codex'));
  });

  it('нет локальных агентов -> выбор и запуск недоступны', async () => {
    renderModal(makeTask({ status: 'REVISION', questions: [], artifacts: [] }), []);

    expect(await screen.findByRole('combobox', { name: 'Агент исполнения' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Запустить агента' })).toBeDisabled();
  });

  it('в статусе Revision запускает агента для задачи', async () => {
    const fetchMock = renderModal(makeTask({ status: 'REVISION', questions: [], artifacts: [] }));

    const button = await screen.findByRole('button', { name: 'Запустить агента' });
    await waitFor(() => expect(button).toBeEnabled());
    await userEvent.click(button);

    await waitFor(() =>
      expect(fetchMock).toHaveBeenCalledWith('/api/v1/task/t1/agent/run', { method: 'POST' }),
    );
  });

  it('AI-задача в любом статусе: есть выбор агента и иконка запуска', async () => {
    renderModal(makeTask({ status: 'BACKLOG', questions: [], artifacts: [] }));
    await screen.findByRole('combobox', { name: 'Агент исполнения' });
    expect(screen.getByRole('button', { name: 'Запустить агента' })).toBeInTheDocument();
    expect(screen.queryByText(/по умолчанию/)).not.toBeInTheDocument();
  });

  it('Manual-задача: нет выбора агента и кнопки запуска даже в Revision', async () => {
    renderModal(makeTask({ status: 'REVISION', manual: true, questions: [], artifacts: [] }));
    await screen.findByRole('img', { name: 'Manual' });
    expect(screen.queryByRole('combobox', { name: 'Агент исполнения' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Запустить агента' })).not.toBeInTheDocument();
  });
});
