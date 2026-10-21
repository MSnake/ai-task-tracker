import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeQuestion } from '../test/fixtures';
import { QuestionLog } from './QuestionLog';

function setup(questions = [makeQuestion()]) {
  const handlers = { onAnswer: vi.fn(), onDeleteQuestion: vi.fn(), onDeleteAnswer: vi.fn() };
  render(<QuestionLog questions={questions} {...handlers} />);
  return handlers;
}

describe('QuestionLog', () => {
  it('показывает «Вопросов пока нет», если журнал пуст', () => {
    setup([]);

    expect(screen.getByText('Вопросов пока нет')).toBeInTheDocument();
  });

  it('у неотвеченного вопроса есть поле ввода и кнопка «Ответить»', async () => {
    const user = userEvent.setup();
    const { onAnswer } = setup();

    expect(screen.getByText('Какой формат нужен?')).toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'Ответить' });
    expect(button).toBeDisabled();

    await user.type(screen.getByLabelText('Ответ'), 'PDF');
    await user.click(button);

    expect(onAnswer).toHaveBeenCalledWith('q1', 'PDF');
  });

  it('у отвеченного вопроса показан ответ без поля ввода', () => {
    setup([makeQuestion({ answer: 'PDF', answerTime: '2026-10-21T11:00:00Z' })]);

    expect(screen.getByText('PDF')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Ответить' })).not.toBeInTheDocument();
  });

  it('удаление ответа требует подтверждения', async () => {
    const user = userEvent.setup();
    const { onDeleteAnswer } = setup([makeQuestion({ answer: 'PDF' })]);

    await user.click(screen.getByRole('button', { name: 'Удалить ответ' }));
    expect(screen.getByText('Удалить ответ?')).toBeInTheDocument();
    expect(onDeleteAnswer).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Удалить' }));
    expect(onDeleteAnswer).toHaveBeenCalledWith('q1');
  });

  it('отмена удаления вопроса ничего не удаляет', async () => {
    const user = userEvent.setup();
    const { onDeleteQuestion } = setup();

    await user.click(screen.getByRole('button', { name: 'Удалить вопрос' }));
    expect(screen.getByText('Удалить вопрос?')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Отмена' }));

    expect(onDeleteQuestion).not.toHaveBeenCalled();
    expect(screen.queryByText('Удалить вопрос?')).not.toBeInTheDocument();
  });

  it('подтверждённое удаление вопроса вызывает обработчик', async () => {
    const user = userEvent.setup();
    const { onDeleteQuestion } = setup();

    await user.click(screen.getByRole('button', { name: 'Удалить вопрос' }));
    await user.click(screen.getByRole('button', { name: 'Удалить' }));

    expect(onDeleteQuestion).toHaveBeenCalledWith('q1');
  });
});
