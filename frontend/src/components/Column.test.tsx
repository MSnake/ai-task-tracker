import { DndContext } from '@dnd-kit/core';
import { render, screen } from '@testing-library/react';

import { makeTask } from '../test/fixtures';
import { Column } from './Column';

const renderColumn = (tasks = [] as ReturnType<typeof makeTask>[], loading = false) =>
  render(
    <DndContext>
      <Column status="BACKLOG" title="Backlog" tasks={tasks} loading={loading} onOpen={() => undefined} />
    </DndContext>,
  );

describe('Column', () => {
  it('показывает «Нет задач» в пустой колонке', () => {
    renderColumn();

    expect(screen.getByText('Нет задач')).toBeInTheDocument();
    expect(screen.getByLabelText('Количество задач')).toHaveTextContent('0');
  });

  it('показывает карточки и счётчик', () => {
    renderColumn([makeTask(), makeTask({ id: 't2', title: 'Вторая' })]);

    expect(screen.getByText('Вторая')).toBeInTheDocument();
    expect(screen.getByLabelText('Количество задач')).toHaveTextContent('2');
    expect(screen.queryByText('Нет задач')).not.toBeInTheDocument();
  });

  it('при загрузке показывает скелетон вместо пустого состояния', () => {
    const { container } = renderColumn([], true);

    expect(container.querySelectorAll('.skeleton').length).toBeGreaterThan(0);
    expect(screen.queryByText('Нет задач')).not.toBeInTheDocument();
  });
});
