import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { AgentInfo, AgentModel } from '../api/types';
import { makeTask } from '../test/fixtures';
import { TaskModal } from './TaskModal';
import { ToastProvider } from './Toast';

const AGENTS: AgentInfo[] = [
  { id: 'pi', name: 'pi', isDefault: true },
  { id: 'codex', name: 'Codex', isDefault: false },
];

const MODELS: Record<string, AgentModel[]> = {
  pi: [
    { id: 'openai/gpt-4o-mini', isDefault: false },
    { id: 'openrouter/anthropic/claude-sonnet-5.5', isDefault: true },
  ],
  codex: [{ id: 'gpt-5', isDefault: false }],
};

function jsonResponse(body: unknown, status = 200) {
  return Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));
}

function renderModal(task: ReturnType<typeof makeTask>, agents: AgentInfo[] = AGENTS) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/v1/agent') {
      return jsonResponse(agents);
    }
    const modelsOf = /^\/api\/v1\/agent\/([^/]+)\/model$/.exec(url);
    if (modelsOf) {
      return jsonResponse(MODELS[decodeURIComponent(modelsOf[1])] ?? []);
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
        aiExecution: true,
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

  it('показывает раздел «Комментарии» с авторами', async () => {
    renderModal(
      makeTask({
        questions: [],
        artifacts: [],
        comments: [
          { id: 'c1', taskId: 't1', authorType: 'HUMAN', kind: 'COMMENT', text: 'Поправь README', createTime: '2026-12-01T10:05:00Z' },
          { id: 'c2', taskId: 't1', authorType: 'AI_REVIEWER', kind: 'REVIEW_REJECTED', text: 'Нет тестов', createTime: '2026-12-02T14:20:00Z' },
        ],
      }),
    );

    expect(await screen.findByRole('heading', { level: 3, name: 'Комментарии' })).toBeInTheDocument();
    expect(screen.getByText('Поправь README')).toBeInTheDocument();
    expect(screen.getByText('Нет тестов')).toBeInTheDocument();
    expect(screen.getByText('AI-Reviewer')).toBeInTheDocument();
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

  it('чекбокс AI-Review сохраняется сразу', async () => {
    const fetchMock = renderModal(makeTask({ questions: [], artifacts: [] }));

    const checkbox = await screen.findByRole('checkbox', { name: 'AI-Review' });
    expect(checkbox).not.toBeChecked();
    await userEvent.click(checkbox);

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ aiCheck: true });
    });
  });

  it('у задачи с ручным исполнением чекбокса AI-Review нет', async () => {
    renderModal(makeTask({ aiExecution: false, questions: [], artifacts: [] }));
    await screen.findByRole('img', { name: 'Ручное исполнение' });

    expect(screen.queryByRole('checkbox', { name: 'AI-Review' })).not.toBeInTheDocument();
  });

  it('показывает сохранённого в задаче агента', async () => {
    renderModal(makeTask({ agent: 'codex', questions: [], artifacts: [] }));

    const select = await screen.findByRole('combobox', { name: 'Агент исполнения' });
    await waitFor(() => expect(select).toHaveValue('codex'));
  });

  async function openModels() {
    const model = await screen.findByRole('combobox', { name: 'Модель LLM' });
    await waitFor(() => expect(model).toBeEnabled());
    await userEvent.click(model);
    return model;
  }

  it('подтягивает модели агента и показывает название модели агента по умолчанию', async () => {
    renderModal(makeTask({ questions: [], artifacts: [] }));

    const model = await screen.findByRole('combobox', { name: 'Модель LLM' });
    await waitFor(() => expect(model).toHaveTextContent('openrouter/anthropic/claude-sonnet-5.5 (по умолчанию)'));
    await openModels();
    expect(screen.getByRole('option', { name: 'openai/gpt-4o-mini' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'openrouter/anthropic/claude-sonnet-5.5 (по умолчанию)' })).toBeInTheDocument();
  });

  it('выбор модели сохраняется в задаче вместе с агентом', async () => {
    const fetchMock = renderModal(makeTask({ questions: [], artifacts: [] }));

    await openModels();
    await userEvent.click(screen.getByRole('option', { name: 'openai/gpt-4o-mini' }));

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ agent: 'pi', agentModel: 'openai/gpt-4o-mini' });
    });
  });

  it('показывает сохранённую в задаче модель', async () => {
    renderModal(makeTask({ agent: 'pi', agentModel: 'openai/gpt-4o-mini', questions: [], artifacts: [] }));

    const model = await screen.findByRole('combobox', { name: 'Модель LLM' });
    await waitFor(() => expect(model).toHaveTextContent('openai/gpt-4o-mini'));
  });

  it('возврат к модели по умолчанию сбрасывает выбор в задаче', async () => {
    const fetchMock = renderModal(
      makeTask({ agent: 'pi', agentModel: 'openai/gpt-4o-mini', questions: [], artifacts: [] }),
    );

    const model = await screen.findByRole('combobox', { name: 'Модель LLM' });
    await waitFor(() => expect(model).toHaveTextContent('openai/gpt-4o-mini'));
    await openModels();
    await userEvent.click(screen.getByRole('option', { name: 'openrouter/anthropic/claude-sonnet-5.5 (по умолчанию)' }));

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ agent: 'pi', agentModel: '' });
    });
  });

  it('при смене агента модель сбрасывается на модель по умолчанию нового агента', async () => {
    const fetchMock = renderModal(
      makeTask({ agent: 'pi', agentModel: 'openai/gpt-4o-mini', questions: [], artifacts: [] }),
    );

    const agent = await screen.findByRole('combobox', { name: 'Агент исполнения' });
    await waitFor(() => expect(agent).toHaveValue('pi'));
    await userEvent.selectOptions(agent, 'codex');

    await waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({ agent: 'codex', agentModel: '' });
    });
  });

  it('у агента нет известной модели по умолчанию -> пояснение, какой агент выбирает модель', async () => {
    renderModal(makeTask({ agent: 'codex', questions: [], artifacts: [] }));

    const model = await screen.findByRole('combobox', { name: 'Модель LLM' });
    await waitFor(() => expect(model).toBeEnabled());
    expect(model).toHaveTextContent('Модель выбирает Codex');
    await openModels();
    expect(screen.getByRole('option', { name: 'gpt-5' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Модель выбирает Codex' })).toBeInTheDocument();
  });

  it('нет локальных агентов -> выбор и запуск недоступны', async () => {
    renderModal(makeTask({ status: 'REVISION', questions: [], artifacts: [] }), []);

    expect(await screen.findByRole('combobox', { name: 'Агент исполнения' })).toBeDisabled();
    expect(screen.getByRole('combobox', { name: 'Модель LLM' })).toBeDisabled();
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
    const agent = await screen.findByRole('combobox', { name: 'Агент исполнения' });
    expect(screen.getByRole('button', { name: 'Запустить агента' })).toBeInTheDocument();
    expect(within(agent).queryByText(/по умолчанию/)).not.toBeInTheDocument();
  });

  it('Задача с ручным исполнением: нет выбора агента и кнопки запуска даже в Revision', async () => {
    renderModal(makeTask({ status: 'REVISION', aiExecution: false, questions: [], artifacts: [] }));
    await screen.findByRole('img', { name: 'Ручное исполнение' });
    expect(screen.queryByRole('combobox', { name: 'Агент исполнения' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Запустить агента' })).not.toBeInTheDocument();
  });

  it('показывает ключ задачи в заголовке карточки', async () => {
    renderModal(makeTask({ key: 'TEAM-7', title: 'Подготовить отчёт' }));

    expect(await screen.findByText('TEAM-7')).toHaveClass('task-view__key');
    expect(screen.getByRole('heading', { name: 'Подготовить отчёт' })).toBeInTheDocument();
  });
});
