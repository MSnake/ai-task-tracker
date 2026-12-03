import { vi } from 'vitest';

import { api } from './client';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

describe('api: рабочие области', () => {
  it('listWorkspaces запрашивает список', async () => {
    const fetchMock = vi.fn(() => json([]));
    vi.stubGlobal('fetch', fetchMock);

    await api.listWorkspaces();

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/workspace', undefined);
  });

  it('createWorkspace отправляет POST с телом', async () => {
    const fetchMock = vi.fn(() => json({ id: 'w1', code: 'TEAM' }, 201));
    vi.stubGlobal('fetch', fetchMock);

    await api.createWorkspace({ code: 'TEAM', name: 'Команда', aiExecution: false });

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/workspace',
      expect.objectContaining({ method: 'POST', body: JSON.stringify({ code: 'TEAM', name: 'Команда', aiExecution: false }) }),
    );
  });

  it('updateWorkspace отправляет PUT на идентификатор', async () => {
    const fetchMock = vi.fn(() => json({ id: 'w1' }));
    vi.stubGlobal('fetch', fetchMock);

    await api.updateWorkspace('w1', { name: 'Новое', isDefault: true });

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/workspace/w1',
      expect.objectContaining({ method: 'PUT', body: JSON.stringify({ name: 'Новое', isDefault: true }) }),
    );
  });

  it('deleteWorkspace отправляет DELETE и принимает 204', async () => {
    const fetchMock = vi.fn(() => Promise.resolve(new Response(null, { status: 204 })));
    vi.stubGlobal('fetch', fetchMock);

    await expect(api.deleteWorkspace('w1')).resolves.toBeUndefined();

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/workspace/w1', { method: 'DELETE' });
  });

  it('runAgents передаёт код области, без кода — запуск по всем областям', async () => {
    const fetchMock = vi.fn(() => json({ runs: [], eligible: 0, started: 0, failed: 0, skippedByLimit: 0 }));
    vi.stubGlobal('fetch', fetchMock);

    await api.runAgents('TEAM');
    await api.runAgents();

    expect(fetchMock).toHaveBeenNthCalledWith(1, '/api/v1/agent/run?workspaceCode=TEAM', { method: 'POST' });
    expect(fetchMock).toHaveBeenNthCalledWith(2, '/api/v1/agent/run', { method: 'POST' });
  });
});
