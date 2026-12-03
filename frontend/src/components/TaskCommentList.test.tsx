import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeComment } from '../test/fixtures';
import { TaskCommentList } from './TaskCommentList';

function setup(comments = [makeComment()]) {
  const handlers = { onAdd: vi.fn(), onDelete: vi.fn() };
  render(<TaskCommentList comments={comments} {...handlers} />);
  return handlers;
}

describe('TaskCommentList', () => {
  it('показывает автора («Человек» или «AI-Reviewer»), время и текст в порядке создания', () => {
    setup([
      makeComment({ id: 'c1', text: 'Первый' }),
      makeComment({ id: 'c2', authorType: 'AI_REVIEWER', kind: 'REVIEW_REJECTED', text: 'Нет тестов' }),
    ]);

    const items = screen.getAllByRole('listitem');
    expect(items).toHaveLength(2);
    expect(items[0]).toHaveTextContent('Человек');
    expect(items[0]).toHaveTextContent('Первый');
    expect(items[1]).toHaveTextContent('AI-Reviewer');
    expect(items[1]).toHaveTextContent('Нет тестов');
    expect(screen.getAllByText(/\d{2}\.\d{2}\.2026/).length).toBeGreaterThan(0);
  });

  it('без комментариев показывает «Комментариев пока нет»', () => {
    setup([]);

    expect(screen.getByText('Комментариев пока нет')).toBeInTheDocument();
  });

  it('вердикты выделены классами, и удалить можно только обычный комментарий', () => {
    setup([
      makeComment({ id: 'c1' }),
      makeComment({ id: 'c2', authorType: 'AI_REVIEWER', kind: 'REVIEW_REJECTED', text: 'Замечание' }),
      makeComment({ id: 'c3', authorType: 'AI_REVIEWER', kind: 'REVIEW_OK', text: 'Замечаний нет' }),
    ]);

    const items = screen.getAllByRole('listitem');
    expect(items[1]).toHaveClass('comment--rejected');
    expect(items[2]).toHaveClass('comment--ok');
    expect(screen.getAllByRole('button', { name: 'Удалить комментарий' })).toHaveLength(1);
  });

  it('добавляет комментарий без пробелов по краям и очищает поле; пустой текст не отправляется', async () => {
    const user = userEvent.setup();
    const { onAdd } = setup();

    const button = screen.getByRole('button', { name: 'Добавить комментарий' });
    expect(button).toBeDisabled();
    await user.type(screen.getByLabelText('Новый комментарий'), '   ');
    expect(button).toBeDisabled();
    await user.clear(screen.getByLabelText('Новый комментарий'));
    await user.type(screen.getByLabelText('Новый комментарий'), '  Поправь README ');
    await user.click(button);

    expect(onAdd).toHaveBeenCalledWith('Поправь README');
    expect(screen.getByLabelText('Новый комментарий')).toHaveValue('');
  });

  it('удаление просит подтверждение «Удалить комментарий?»', async () => {
    const user = userEvent.setup();
    const { onDelete } = setup();

    await user.click(screen.getByRole('button', { name: 'Удалить комментарий' }));
    expect(screen.getByRole('alertdialog', { name: 'Удалить комментарий?' })).toBeInTheDocument();
    expect(onDelete).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: 'Удалить' }));

    expect(onDelete).toHaveBeenCalledWith('c1');
  });
});
