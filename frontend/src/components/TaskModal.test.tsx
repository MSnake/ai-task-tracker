import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { vi } from 'vitest';

import { makeTask } from '../test/fixtures';
import { TaskModal } from './TaskModal';
import { ToastProvider } from './Toast';

function renderModal(task: ReturnType<typeof makeTask>) {
  vi.stubGlobal(
    'fetch',
    vi.fn(() =>
      Promise.resolve(new Response(JSON.stringify(task), { status: 200, headers: { 'Content-Type': 'application/json' } })),
    ),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <TaskModal taskId={task.id} onClose={() => undefined} />
      </ToastProvider>
    </QueryClientProvider>,
  );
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
});
