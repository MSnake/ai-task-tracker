import { DndContext } from '@dnd-kit/core';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import { makeTask } from '../test/fixtures';
import { REVISION_STORAGE_KEY, RevisionDrawer } from './RevisionDrawer';

const renderDrawer = (tasks = [] as ReturnType<typeof makeTask>[]) =>
  render(
    <DndContext>
      <RevisionDrawer tasks={tasks} onOpen={() => undefined} />
    </DndContext>,
  );

describe('RevisionDrawer', () => {
  it('по умолчанию скрыта, видна только шторка', () => {
    renderDrawer();

    const tab = screen.getByRole('button', { name: 'Показать панель Revision' });
    expect(tab).toHaveAttribute('aria-expanded', 'false');
    expect(screen.getByTestId('revision-panel')).not.toHaveClass('revision--open');
  });

  it('открывается и скрывается кликом по шторке и запоминает состояние', async () => {
    const user = userEvent.setup();
    renderDrawer();

    await user.click(screen.getByRole('button', { name: 'Показать панель Revision' }));
    expect(screen.getByRole('button', { name: 'Скрыть панель Revision' })).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByTestId('revision-panel')).toHaveClass('revision--open');
    expect(localStorage.getItem(REVISION_STORAGE_KEY)).toBe('true');

    await user.click(screen.getByRole('button', { name: 'Скрыть панель Revision' }));
    expect(screen.getByTestId('revision-panel')).not.toHaveClass('revision--open');
    expect(localStorage.getItem(REVISION_STORAGE_KEY)).toBe('false');
  });

  it('восстанавливает состояние из localStorage', () => {
    localStorage.setItem(REVISION_STORAGE_KEY, 'true');
    renderDrawer();

    expect(screen.getByTestId('revision-panel')).toHaveClass('revision--open');
  });

  it('показывает заголовок и задачи с неотвеченными вопросами', () => {
    renderDrawer([makeTask({ status: 'REVISION', unansweredQuestionsCount: 2 })]);

    expect(screen.getByText('Вопросы к человеку')).toBeInTheDocument();
    expect(screen.getByText('Неотвеченных вопросов: 2')).toBeInTheDocument();
  });
});
