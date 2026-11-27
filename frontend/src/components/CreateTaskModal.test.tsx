import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { Workspace } from '../api/types';
import { makeTask, makeWorkspace } from '../test/fixtures';
import { CreateTaskModal } from './CreateTaskModal';
import { ToastProvider } from './Toast';

const team = makeWorkspace({ id: 'w1', code: 'TEAM', name: 'Команда разработки', isDefault: true });
const other = makeWorkspace({ id: 'w2', code: 'TEAMCVSI', name: 'Команда CVSI' });

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

function setup(workspace?: Workspace, createStatus = 201) {
  const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/v1/workspace') {
      return json([team, other]);
    }
    if (init?.method === 'POST') {
      return createStatus === 201 ? json(makeTask(), 201) : json({ message: 'Рабочая область не найдена' }, createStatus);
    }
    return json([]);
  });
  vi.stubGlobal('fetch', fetchMock);
  const onClose = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <CreateTaskModal workspace={workspace} onClose={onClose} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return { fetchMock, onClose, user: userEvent.setup() };
}

const createBody = (fetchMock: ReturnType<typeof vi.fn>) => {
  const call = fetchMock.mock.calls.find(([url, init]) => url === '/api/v1/task' && init?.method === 'POST');
  return call ? JSON.parse(String(call[1].body)) : undefined;
};

describe('CreateTaskModal', () => {
  it('на доске области заголовок содержит код области, поля области нет, задача создаётся в ней', async () => {
    const { fetchMock, onClose, user } = setup(other);

    expect(screen.getByRole('dialog', { name: 'Новая задача в TEAMCVSI' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Рабочая область')).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(createBody(fetchMock)).toMatchObject({ title: 'Задача', workspaceId: 'w2' });
  });

  it('на «Все задачи» виден список областей, уходит выбранная область', async () => {
    const { fetchMock, onClose, user } = setup(undefined);

    expect(screen.getByRole('dialog', { name: 'Новая задача' })).toBeInTheDocument();
    const select = await screen.findByLabelText('Рабочая область');
    await waitFor(() => expect(select).toHaveValue('w1'));
    await user.selectOptions(select, 'w2');
    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(createBody(fetchMock)).toMatchObject({ workspaceId: 'w2' });
  });

  it('ошибка сервера показывается уведомлением, окно остаётся открытым', async () => {
    const { onClose, user } = setup(team, 404);

    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Рабочая область не найдена');
    expect(onClose).not.toHaveBeenCalled();
  });
});
