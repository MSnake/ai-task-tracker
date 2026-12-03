import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { Workspace } from '../api/types';
import { makeTask, makeWorkspace } from '../test/fixtures';
import { TaskForm } from './TaskForm';

const team = makeWorkspace({ id: 'w1', code: 'TEAM', name: 'Команда разработки', isDefault: true });
const manualArea = makeWorkspace({ id: 'w2', code: 'TEAMCVSI', name: 'Команда CVSI', aiExecution: false });

function setup(props: { fixedWorkspace?: Workspace; workspaces?: Workspace[] }) {
  const onSubmit = vi.fn();
  render(<TaskForm {...props} onSubmit={onSubmit} onCancel={() => undefined} />);
  return { onSubmit, user: userEvent.setup() };
}

describe('TaskForm: рабочая область', () => {
  it('на доске области поля выбора области нет, задача уходит в эту область', async () => {
    const { onSubmit, user } = setup({ fixedWorkspace: team });

    expect(screen.queryByLabelText('Рабочая область')).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ title: 'Задача', workspaceId: 'w1' }));
  });

  it('«AI исполнение» области снято сразу, когда область зафиксирована', () => {
    setup({ fixedWorkspace: manualArea });

    expect(screen.getByRole('checkbox', { name: 'AI исполнение' })).not.toBeChecked();
  });

  it('на «Все задачи» есть обязательный выбор области, предвыбрана область по умолчанию', async () => {
    const { onSubmit, user } = setup({ workspaces: [manualArea, team] });

    expect(screen.getByLabelText('Рабочая область')).toHaveValue('w1');
    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.selectOptions(screen.getByLabelText('Рабочая область'), 'w2');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ workspaceId: 'w2' }));
  });

  it('без области по умолчанию выбор пуст и форма не отправляется', async () => {
    const { onSubmit, user } = setup({ workspaces: [makeWorkspace({ id: 'w3', code: 'ONE', isDefault: false })] });

    await user.type(screen.getByLabelText('Название'), 'Задача');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Выберите рабочую область');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('при смене области «AI исполнение» обновляется, пока пользователь не менял чекбокс вручную', async () => {
    const { user } = setup({ workspaces: [team, manualArea] });
    const aiExecution = screen.getByRole('checkbox', { name: 'AI исполнение' });
    expect(aiExecution).toBeChecked();

    await user.selectOptions(screen.getByLabelText('Рабочая область'), 'w2');
    expect(aiExecution).not.toBeChecked();

    await user.click(aiExecution);
    expect(aiExecution).toBeChecked();
    await user.selectOptions(screen.getByLabelText('Рабочая область'), 'w1');
    await user.selectOptions(screen.getByLabelText('Рабочая область'), 'w2');
    expect(aiExecution).toBeChecked();
  });

  it('при редактировании задачи поля области нет и область не отправляется', async () => {
    const { onSubmit, user } = setup({ workspaces: [team, manualArea] });
    expect(screen.getByLabelText('Рабочая область')).toBeInTheDocument();
    onSubmit.mockClear();

    const editSubmit = vi.fn();
    render(
      <TaskForm task={makeTask({ title: 'Старая' })} workspaces={[team, manualArea]} onSubmit={editSubmit} onCancel={() => undefined} />,
    );
    await user.click(screen.getAllByRole('button', { name: 'Сохранить' })[1]);

    expect(screen.getAllByLabelText('Рабочая область')).toHaveLength(1);
    expect(editSubmit).toHaveBeenCalledTimes(1);
    expect(editSubmit.mock.calls[0][0].workspaceId).toBeUndefined();
  });
});
