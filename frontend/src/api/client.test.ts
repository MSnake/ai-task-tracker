import { vi } from 'vitest';

import { api, ApiError } from './client';

const json = (body: unknown, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }));

describe('api: запуски агентов', () => {
  it('listAgentRuns передаёт фильтры в строке запроса', async () => {
    const fetchMock = vi.fn(() => json([]));
    vi.stubGlobal('fetch', fetchMock);

    await api.listAgentRuns({ status: 'RUNNING', active: true });

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run?status=RUNNING&active=true', undefined);
  });

  it('listAgentRuns без фильтра обращается без параметров', async () => {
    const fetchMock = vi.fn(() => json([]));
    vi.stubGlobal('fetch', fetchMock);

    await api.listAgentRuns();

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run', undefined);
  });

  it('listAgentRuns передаёт taskId и active=false', async () => {
    const fetchMock = vi.fn(() => json([]));
    vi.stubGlobal('fetch', fetchMock);

    await api.listAgentRuns({ taskId: 't1', active: false });

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run?taskId=t1&active=false', undefined);
  });

  it('stopAgentRun отправляет POST на /stop', async () => {
    const fetchMock = vi.fn(() => json({ id: 'r1', status: 'STOPPED', active: false }));
    vi.stubGlobal('fetch', fetchMock);

    const run = await api.stopAgentRun('r1');

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run/r1/stop', { method: 'POST' });
    expect(run.status).toBe('STOPPED');
  });

  it('stopAllAgentRuns отправляет POST на /stop-all', async () => {
    const fetchMock = vi.fn(() => json({ stopped: 2 }));
    vi.stubGlobal('fetch', fetchMock);

    const result = await api.stopAllAgentRuns();

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/run/stop-all', { method: 'POST' });
    expect(result.stopped).toBe(2);
  });

  it('getDispatcherStatus запрашивает состояние диспетчера', async () => {
    const fetchMock = vi.fn(() => json({ enabled: true, interval: 'PT30S', lastTickAt: null }));
    vi.stubGlobal('fetch', fetchMock);

    const status = await api.getDispatcherStatus();

    expect(fetchMock).toHaveBeenCalledWith('/api/v1/agent/dispatcher', undefined);
    expect(status.enabled).toBe(true);
  });

  it('getAgentRunLog возвращает текст лога', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('строка 1\nстрока 2', { status: 200 }))));

    expect(await api.getAgentRunLog('r1')).toBe('строка 1\nстрока 2');
  });

  it('ошибка 409 превращается в ApiError с сообщением сервера', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Агент уже не работает' }, 409)));

    await expect(api.stopAgentRun('r1')).rejects.toMatchObject({
      message: 'Агент уже не работает',
      status: 409,
    });
    await expect(api.stopAgentRun('r1')).rejects.toBeInstanceOf(ApiError);
  });

  it('ошибка получения лога тоже превращается в ApiError', async () => {
    vi.stubGlobal('fetch', vi.fn(() => json({ message: 'Запуск агента не найден' }, 404)));

    await expect(api.getAgentRunLog('r1')).rejects.toMatchObject({ message: 'Запуск агента не найден', status: 404 });
  });
});
