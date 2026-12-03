import { DndContext } from '@dnd-kit/core';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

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

  it('показывает голову человека (ручное исполнение) и голову робота (AI)', () => {
    const { unmount } = renderCard(makeTask({ aiExecution: false }));
    expect(screen.getByRole('img', { name: 'Ручное исполнение' })).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: 'AI' })).not.toBeInTheDocument();
    unmount();

    renderCard(makeTask({ aiExecution: true }));
    expect(screen.getByRole('img', { name: 'AI' })).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: 'Ручное исполнение' })).not.toBeInTheDocument();
  });

  it('показывает кнопку запуска агента только у задач с AI-исполнением', async () => {
    const user = userEvent.setup();
    const onRun = vi.fn();
    const onOpen = vi.fn();
    const { unmount } = render(
      <DndContext>
        <TaskCard task={makeTask({ aiExecution: true })} onOpen={onOpen} onRunAgent={onRun} />
      </DndContext>,
    );

    await user.click(screen.getByRole('button', { name: 'Запустить агента для задачи' }));
    expect(onRun).toHaveBeenCalledWith('t1');
    expect(onOpen).not.toHaveBeenCalled();
    unmount();

    render(
      <DndContext>
        <TaskCard task={makeTask({ aiExecution: false })} onOpen={onOpen} onRunAgent={onRun} />
      </DndContext>,
    );
    expect(screen.queryByRole('button', { name: 'Запустить агента для задачи' })).not.toBeInTheDocument();
  });

  it('метка проверки видна у каждой карточки, в том числе в In Progress', () => {
    const { unmount } = renderCard(makeTask({ status: 'IN_PROGRESS', aiCheck: true }));
    expect(screen.getByText('AI-Review')).toBeInTheDocument();
    unmount();

    renderCard(makeTask({ status: 'IN_PROGRESS', aiCheck: false }));
    expect(screen.getByText('Manual Check')).toBeInTheDocument();
  });

  it('в Checking показывает состояние проверки', () => {
    const { unmount } = render(
      <DndContext>
        <TaskCard task={makeTask({ status: 'CHECKING', aiCheck: true })} onOpen={() => undefined} reviewing />
      </DndContext>,
    );
    expect(screen.getByText('проверяет AI-Reviewer')).toBeInTheDocument();
    unmount();

    renderCard(makeTask({ status: 'CHECKING', aiCheck: true }));
    expect(screen.getByText('ждёт проверки')).toBeInTheDocument();
  });

  it('в Analyse после замечаний показывает «есть замечания проверки»', () => {
    renderCard(makeTask({ status: 'ANALYSE', aiCheck: true, reviewRejected: true }));

    expect(screen.getByText('есть замечания проверки')).toBeInTheDocument();
  });

  it('перетаскиваемая копия (overlay) содержит кнопку запуска, метку проверки и состояние', () => {
    render(
      <DndContext>
        <TaskCard task={makeTask({ status: 'CHECKING', aiCheck: true })} onOpen={() => undefined} onRunAgent={() => undefined} overlay />
      </DndContext>,
    );

    expect(screen.getByRole('button', { name: 'Запустить агента для задачи' })).toBeInTheDocument();
    expect(screen.getByText('AI-Review')).toBeInTheDocument();
    expect(screen.getByText('ждёт проверки')).toBeInTheDocument();
  });

  it('название задачи стоит в элементе со стилем заголовка карточки (жирный шрифт задан в styles.css)', () => {
    renderCard();

    expect(screen.getByText('Подготовить отчёт')).toHaveClass('task-card__title');
  });

  it('показывает эмодзи вместо картинки', () => {
    renderCard(makeTask({ iconType: 'EMOJI', iconEmoji: '🚀' }));

    expect(screen.getByText('🚀')).toBeInTheDocument();
  });

  it('показывает число неотвеченных вопросов в панели Revision', () => {
    renderCard(makeTask({ unansweredQuestionsCount: 3 }), true);

    expect(screen.getByText('Неотвеченных вопросов: 3')).toBeInTheDocument();
  });

  it('показывает ключ задачи', () => {
    renderCard(makeTask({ key: 'TEAM-7' }));

    expect(screen.getByText('TEAM-7')).toHaveClass('task-card__key');
  });

  it('метка области показывается только при showWorkspace', () => {
    const task = makeTask({ key: 'TEAM-7', workspaceCode: 'TEAM' });
    const { rerender } = render(
      <DndContext>
        <TaskCard task={task} onOpen={() => undefined} />
      </DndContext>,
    );
    expect(screen.queryByTitle('Рабочая область TEAM')).not.toBeInTheDocument();

    rerender(
      <DndContext>
        <TaskCard task={task} onOpen={() => undefined} showWorkspace />
      </DndContext>,
    );
    expect(screen.getByTitle('Рабочая область TEAM')).toHaveTextContent('TEAM');
  });

  it('без ключа (старые данные) ключ не показывается', () => {
    renderCard(makeTask({ key: null }));

    expect(document.querySelector('.task-card__key')).toBeNull();
  });
});
