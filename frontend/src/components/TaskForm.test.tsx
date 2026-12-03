import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { Task } from '../api/types';
import { makeTask, makeWorkspace } from '../test/fixtures';
import { TaskForm } from './TaskForm';

function setup(task?: Task) {
  const onSubmit = vi.fn();
  const onCancel = vi.fn();
  render(<TaskForm task={task} fixedWorkspace={task ? undefined : makeWorkspace()} onSubmit={onSubmit} onCancel={onCancel} />);
  return { onSubmit, onCancel };
}

describe('TaskForm', () => {
  it('не сохраняет с пустым заголовком и показывает ошибку', async () => {
    const user = userEvent.setup();
    const { onSubmit } = setup();

    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Заголовок задачи обязателен');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('сохраняет новую задачу без изменения иконки и дедлайна', async () => {
    const user = userEvent.setup();
    const { onSubmit } = setup();

    await user.type(screen.getByLabelText('Название'), '  Новая задача ');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith({
      title: 'Новая задача',
      description: '',
      aiExecution: true,
      aiCheck: false,
      solution: '',
      dueDate: null,
      icon: { kind: 'keep' },
      workspaceId: 'w1',
    });
  });

  it('передаёт дедлайн как начало дня UTC и эмодзи-иконку', async () => {
    const user = userEvent.setup();
    const { onSubmit } = setup();

    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.type(screen.getByLabelText('Дедлайн'), '2026-11-01');
    await user.click(screen.getByRole('button', { name: 'Эмодзи' }));
    await user.click(screen.getByRole('button', { name: 'Эмодзи 🚀' }));
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({ dueDate: '2026-11-01T00:00:00Z', icon: { kind: 'emoji', emoji: '🚀' } }),
    );
  });

  it('отклоняет файл неподдерживаемого типа', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const { onSubmit } = setup();

    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Картинка' }));
    await user.upload(screen.getByLabelText('Файл иконки'), new File(['x'], 'a.gif', { type: 'image/gif' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Неподдерживаемый тип файла');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('отклоняет файл больше 1 МБ', async () => {
    const user = userEvent.setup();
    setup();

    await user.click(screen.getByRole('button', { name: 'Картинка' }));
    const big = new File([new Uint8Array(1024 * 1024 + 1)], 'big.png', { type: 'image/png' });
    await user.upload(screen.getByLabelText('Файл иконки'), big);

    expect(screen.getByRole('alert')).toHaveTextContent('Размер файла превышает 1 МБ');
  });

  it('при редактировании подставляет значения задачи', () => {
    setup(makeTask({ title: 'Старое', description: 'Описание', dueDate: '2026-12-05T00:00:00Z' }));

    expect(screen.getByLabelText('Название')).toHaveValue('Старое');
    expect(screen.getByLabelText('Описание')).toHaveValue('Описание');
    expect(screen.getByLabelText('Дедлайн')).toHaveValue('2026-12-05');
  });
});

describe('TaskForm: AI-Review', () => {
  it('по умолчанию снят; отмеченный уходит как aiCheck', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<TaskForm fixedWorkspace={makeWorkspace()} onSubmit={onSubmit} onCancel={() => undefined} />);

    const checkbox = screen.getByLabelText('AI-Review');
    expect(checkbox).not.toBeChecked();
    await user.type(screen.getByLabelText('Название'), 'Проверяемая');
    await user.click(checkbox);
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ aiCheck: true }));
  });

  it('значение берётся из области', () => {
    render(<TaskForm fixedWorkspace={makeWorkspace({ aiCheck: true })} onSubmit={() => undefined} onCancel={() => undefined} />);

    expect(screen.getByLabelText('AI-Review')).toBeChecked();
  });

  it('при снятом «AI исполнение» AI-Review снят и недоступен, aiCheck уходит false', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<TaskForm fixedWorkspace={makeWorkspace()} onSubmit={onSubmit} onCancel={() => undefined} />);

    await user.type(screen.getByLabelText('Название'), 'Ручная');
    await user.click(screen.getByLabelText('AI-Review'));
    expect(screen.getByLabelText('AI-Review')).toBeChecked();
    await user.click(screen.getByLabelText('AI исполнение'));

    expect(screen.getByLabelText('AI-Review')).not.toBeChecked();
    expect(screen.getByLabelText('AI-Review')).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ aiExecution: false, aiCheck: false }));
  });
});

describe('TaskForm: AI исполнение', () => {
  it('по умолчанию отмечено, а снятие галочки отправляется как ручное исполнение', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<TaskForm fixedWorkspace={makeWorkspace()} onSubmit={onSubmit} onCancel={() => undefined} />);

    const checkbox = screen.getByLabelText('AI исполнение');
    expect(checkbox).toBeChecked();
    await user.type(screen.getByLabelText('Название'), 'Ручная');
    await user.click(checkbox);
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ aiExecution: false }));
  });

  it('при редактировании задачи с ручным исполнением галочка снята и её можно поставить', async () => {
    const user = userEvent.setup();
    const onSubmit = vi.fn();
    render(<TaskForm task={makeTask({ aiExecution: false })} onSubmit={onSubmit} onCancel={() => undefined} />);

    const checkbox = screen.getByLabelText('AI исполнение');
    expect(checkbox).not.toBeChecked();
    await user.click(checkbox);
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ aiExecution: true }));
  });
});
