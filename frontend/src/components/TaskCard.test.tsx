import { DndContext } from '@dnd-kit/core';
import { render, screen } from '@testing-library/react';

import { makeTask } from '../test/fixtures';
import { TaskCard } from './TaskCard';

const renderCard = (task = makeTask(), showQuestions = false) =>
  render(
    <DndContext>
      <TaskCard task={task} onOpen={() => undefined} showQuestions={showQuestions} />
    </DndContext>,
  );

describe('TaskCard', () => {
  it('показывает иконку, название и дату заведения без дедлайна', () => {
    renderCard();

    expect(screen.getByText('Подготовить отчёт')).toBeInTheDocument();
    expect(screen.getByTestId('task-icon')).toBeInTheDocument();
    expect(screen.getByText(/Создана: \d{2}\.\d{2}\.2026/)).toBeInTheDocument();
    expect(screen.queryByText(/Дедлайн/)).not.toBeInTheDocument();
  });

  it('показывает дедлайн в формате дд.мм.гггг', () => {
    renderCard(makeTask({ dueDate: '2099-11-01T00:00:00Z' }));

    const due = screen.getByText('Дедлайн: 01.11.2099');
    expect(due).toBeInTheDocument();
    expect(due).not.toHaveClass('task-card__due--overdue');
  });

  it('выделяет просроченный дедлайн', () => {
    renderCard(makeTask({ dueDate: '2020-01-01T00:00:00Z' }));

    expect(screen.getByText('Дедлайн: 01.01.2020')).toHaveClass('task-card__due--overdue');
  });

  it('показывает метку Manual только у помеченных задач', () => {
    const { unmount } = renderCard(makeTask({ manual: true }));
    expect(screen.getByText('Manual')).toBeInTheDocument();
    unmount();

    renderCard(makeTask({ manual: false }));
    expect(screen.queryByText('Manual')).not.toBeInTheDocument();
  });

  it('показывает эмодзи вместо картинки', () => {
    renderCard(makeTask({ iconType: 'EMOJI', iconEmoji: '🚀' }));

    expect(screen.getByText('🚀')).toBeInTheDocument();
  });

  it('показывает число неотвеченных вопросов в панели Revision', () => {
    renderCard(makeTask({ unansweredQuestionsCount: 3 }), true);

    expect(screen.getByText('Неотвеченных вопросов: 3')).toBeInTheDocument();
  });
});
