import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeWorkspace } from '../test/fixtures';
import { ToastProvider } from './Toast';
import { WorkspacesPage } from './WorkspacesPage';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

const workspaces = [
  makeWorkspace({ id: 'w1', code: 'TEAM', name: 'Команда разработки', isDefault: true, tasksCount: 8 }),
  makeWorkspace({ id: 'w2', code: 'TEAMCVSI', name: 'Команда CVSI', aiExecution: false, tasksCount: 4 }),
  makeWorkspace({ id: 'w3', code: 'EMPTY', name: 'Пустая', tasksCount: 0 }),
];

function setup(handlers: Partial<Record<'POST' | 'PUT' | 'DELETE', () => Promise<Response>>> = {}) {
  const fetchMock = vi.fn((_url: string, init?: RequestInit) => {
    const method = (init?.method ?? 'GET') as 'GET' | 'POST' | 'PUT' | 'DELETE';
    if (method === 'GET') {
      return json(workspaces);
    }
    return handlers[method]?.() ?? (method === 'DELETE' ? Promise.resolve(new Response(null, { status: 204 })) : json(workspaces[0]));
  });
  vi.stubGlobal('fetch', fetchMock);
  const onBack = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <WorkspacesPage onBack={onBack} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return { fetchMock, onBack, user: userEvent.setup() };
}

const bodyOf = (fetchMock: ReturnType<typeof vi.fn>, method: string) => {
  const call = fetchMock.mock.calls.find(([, init]) => init?.method === method);
  return call ? { url: call[0] as string, body: call[1].body ? JSON.parse(String(call[1].body)) : undefined } : undefined;
};

describe('WorkspacesPage', () => {
  it('показывает таблицу областей: код, название, AI исполнение, число задач, звёздочку у области по умолчанию', async () => {
    setup();

    const row = (await screen.findByText('Команда разработки')).closest('tr') as HTMLElement;
    expect(within(row).getByText('TEAM')).toBeInTheDocument();
    expect(within(row).getByText('8')).toBeInTheDocument();
    expect(within(row).getByText('★')).toBeInTheDocument();
    const manualRow = screen.getByText('Команда CVSI').closest('tr') as HTMLElement;
    expect(within(manualRow).getAllByText('нет')).toHaveLength(2);
    expect(screen.getByRole('columnheader', { name: 'AI-Review' })).toBeInTheDocument();
    expect(within(row).getByText('да')).toBeInTheDocument();
  });

  it('«Вернуться к доске» вызывает onBack', async () => {
    const { onBack, user } = setup();

    await user.click(await screen.findByRole('button', { name: 'Вернуться к доске' }));

    expect(onBack).toHaveBeenCalledTimes(1);
  });

  it('создаёт область: код задаётся один раз', async () => {
    const { fetchMock, user } = setup();

    await user.click(await screen.findByRole('button', { name: 'Новая область' }));
    await user.type(screen.getByLabelText('Код'), 'new1');
    await user.type(screen.getByLabelText('Название'), 'Новая');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    await waitFor(() => expect(bodyOf(fetchMock, 'POST')).toBeDefined());
    expect(bodyOf(fetchMock, 'POST')).toEqual({
      url: '/api/v1/workspace',
      body: { code: 'NEW1', name: 'Новая', description: '', aiExecution: true, aiCheck: false, isDefault: false },
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('изменяет область без кода в теле запроса', async () => {
    const { fetchMock, user } = setup();

    await user.click(await screen.findByRole('button', { name: 'Изменить TEAMCVSI' }));
    expect(screen.getByLabelText('Код')).toBeDisabled();
    await user.clear(screen.getByLabelText('Название'));
    await user.type(screen.getByLabelText('Название'), 'CVSI 2');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    await waitFor(() => expect(bodyOf(fetchMock, 'PUT')).toBeDefined());
    const put = bodyOf(fetchMock, 'PUT')!;
    expect(put.url).toBe('/api/v1/workspace/w2');
    expect(put.body.name).toBe('CVSI 2');
    expect(put.body).not.toHaveProperty('code');
  });

  it('корзина недоступна у области с задачами и у области по умолчанию', async () => {
    setup();

    expect(await screen.findByRole('button', { name: 'Удалить TEAM' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Удалить TEAMCVSI' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Удалить EMPTY' })).toBeEnabled();
  });

  it('удаление пустой области требует подтверждения', async () => {
    const { fetchMock, user } = setup();

    await user.click(await screen.findByRole('button', { name: 'Удалить EMPTY' }));
    expect(bodyOf(fetchMock, 'DELETE')).toBeUndefined();
    await user.click(screen.getByRole('button', { name: 'Удалить' }));

    await waitFor(() => expect(bodyOf(fetchMock, 'DELETE')?.url).toBe('/api/v1/workspace/w3'));
  });

  it('ошибка сервера при сохранении показывается уведомлением', async () => {
    const { user } = setup({ POST: () => json({ message: 'Рабочая область с кодом NEW1 уже существует' }, 409) });

    await user.click(await screen.findByRole('button', { name: 'Новая область' }));
    await user.type(screen.getByLabelText('Код'), 'NEW1');
    await user.type(screen.getByLabelText('Название'), 'Новая');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(await screen.findByText('Рабочая область с кодом NEW1 уже существует')).toBeInTheDocument();
  });

  it('звёздочка у другой области назначает её областью по умолчанию', async () => {
    const { fetchMock, user } = setup();

    await user.click(await screen.findByRole('button', { name: 'Сделать областью по умолчанию: TEAMCVSI' }));

    await waitFor(() => expect(bodyOf(fetchMock, 'PUT')).toBeDefined());
    expect(bodyOf(fetchMock, 'PUT')).toEqual({ url: '/api/v1/workspace/w2', body: { isDefault: true } });
  });
});
