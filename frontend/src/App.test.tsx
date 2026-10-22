import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { vi } from 'vitest';

import { App } from './App';
import { ToastProvider } from './components/Toast';

describe('App', () => {
  it('не показывает заголовок страницы, кнопка «Добавить задачу» стоит первой слева', () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('[]', { status: 200 }))));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ToastProvider>
          <App />
        </ToastProvider>
      </QueryClientProvider>,
    );

    expect(screen.queryByText('Трекер задач для ИИ-агентов')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { level: 1 })).not.toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'Добавить задачу' });
    expect(button.parentElement?.firstElementChild).toBe(button);
  });
});
