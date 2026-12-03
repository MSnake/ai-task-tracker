import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { Workspace } from '../api/types';
import { makeWorkspace } from '../test/fixtures';
import { WorkspaceForm } from './WorkspaceForm';

function setup(workspace?: Workspace) {
  const onSubmit = vi.fn();
  const onCancel = vi.fn();
  render(<WorkspaceForm workspace={workspace} onSubmit={onSubmit} onCancel={onCancel} />);
  return { onSubmit, onCancel, user: userEvent.setup() };
}

describe('WorkspaceForm', () => {
  it('при создании код вводится заглавными и уходит вместе с остальными полями', async () => {
    const { onSubmit, user } = setup();

    await user.type(screen.getByLabelText('Код'), 'team1');
    expect(screen.getByLabelText('Код')).toHaveValue('TEAM1');
    await user.type(screen.getByLabelText('Название'), 'Команда');
    await user.type(screen.getByLabelText('Описание'), 'Продукт');
    const aiExecution = screen.getByRole('checkbox', { name: /Новые задачи по-умолчанию для AI исполнения/ });
    expect(aiExecution).toBeChecked();
    await user.click(aiExecution);
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith({
      code: 'TEAM1',
      name: 'Команда',
      description: 'Продукт',
      aiExecution: false,
      aiCheck: false,
      isDefault: false,
    });
  });

  it('«Новые задачи по-умолчанию с AI-Review» по умолчанию снято и уходит как aiCheck', async () => {
    const { onSubmit, user } = setup();

    const checkbox = screen.getByRole('checkbox', { name: /Новые задачи по-умолчанию с AI-Review/ });
    expect(checkbox).not.toBeChecked();
    await user.type(screen.getByLabelText('Код'), 'team');
    await user.type(screen.getByLabelText('Название'), 'Команда');
    await user.click(checkbox);
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ aiCheck: true, aiExecution: true }));
  });

  it.each(['1ABC', 'ABC-1', 'КОМАНДА'])('код «%s» отклоняется до отправки', async (code) => {
    const { onSubmit, user } = setup();

    await user.type(screen.getByLabelText('Код'), code);
    await user.type(screen.getByLabelText('Название'), 'Команда');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Код области');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('пустой код и пустое название не отправляются', async () => {
    const { onSubmit, user } = setup();

    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(screen.getAllByRole('alert').map((item) => item.textContent).join(' ')).toContain('Название области обязательно');
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('при изменении код виден, но не редактируется и не отправляется', async () => {
    const { onSubmit, user } = setup(makeWorkspace({ code: 'TEAM', name: 'Старое' }));

    expect(screen.getByLabelText('Код')).toHaveValue('TEAM');
    expect(screen.getByLabelText('Код')).toBeDisabled();
    await user.clear(screen.getByLabelText('Название'));
    await user.type(screen.getByLabelText('Название'), 'Новое');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));

    expect(onSubmit).toHaveBeenCalledTimes(1);
    expect(onSubmit.mock.calls[0][0]).toEqual(expect.objectContaining({ name: 'Новое' }));
    expect(onSubmit.mock.calls[0][0]).not.toHaveProperty('code');
  });

  it('поле «Владелец» всегда недоступно для ввода', () => {
    setup(makeWorkspace());

    expect(screen.getByLabelText('Владелец')).toBeDisabled();
  });

  it('у области по умолчанию флаг отмечен и недоступен (снять нельзя)', () => {
    setup(makeWorkspace({ isDefault: true }));

    const flag = screen.getByRole('checkbox', { name: /Область по умолчанию/ });
    expect(flag).toBeChecked();
    expect(flag).toBeDisabled();
  });

  it('«Отмена» вызывает onCancel', async () => {
    const { onCancel, user } = setup();

    await user.click(screen.getByRole('button', { name: 'Отмена' }));

    expect(onCancel).toHaveBeenCalledTimes(1);
  });
});
