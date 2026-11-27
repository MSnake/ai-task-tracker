import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { makeTask, makeWorkspace } from '../test/fixtures';
import { WorkspaceSidebar } from './WorkspaceSidebar';

const workspaces = [
  makeWorkspace({ id: 'w1', code: 'TEAM', name: 'Команда разработки', isDefault: true }),
  makeWorkspace({ id: 'w2', code: 'TEAMCVSI', name: 'Команда CVSI' }),
];
const tasks = [
  makeTask({ id: 't1', workspaceCode: 'TEAM' }),
  makeTask({ id: 't2', workspaceCode: 'TEAM' }),
  makeTask({ id: 't3', workspaceCode: 'TEAMCVSI' }),
];

function setup(selected: string, onSelect = vi.fn(), onManage = vi.fn()) {
  render(<WorkspaceSidebar workspaces={workspaces} tasks={tasks} selected={selected} onSelect={onSelect} onManage={onManage} />);
  return { onSelect, onManage };
}

describe('WorkspaceSidebar', () => {
  it('показывает «Все задачи» и области со счётчиками задач', () => {
    setup('all');

    expect(within(screen.getByRole('button', { name: /Все задачи/ })).getByText('3')).toBeInTheDocument();
    expect(within(screen.getByRole('button', { name: /TEAM\b/ })).getByText('2')).toBeInTheDocument();
    expect(within(screen.getByRole('button', { name: /TEAMCVSI/ })).getByText('1')).toBeInTheDocument();
    expect(screen.getByText('Команда разработки')).toBeInTheDocument();
  });

  it('звёздочка только у области по умолчанию', () => {
    setup('all');

    expect(within(screen.getByRole('button', { name: /TEAM\b/ })).getByTitle('Область по умолчанию')).toBeInTheDocument();
    expect(within(screen.getByRole('button', { name: /TEAMCVSI/ })).queryByTitle('Область по умолчанию')).not.toBeInTheDocument();
    expect(screen.getAllByTitle('Область по умолчанию')).toHaveLength(1);
  });

  it('клик выбирает область или общую доску', async () => {
    const { onSelect } = setup('TEAM');
    const user = userEvent.setup();

    await user.click(screen.getByRole('button', { name: /TEAMCVSI/ }));
    await user.click(screen.getByRole('button', { name: /Все задачи/ }));

    expect(onSelect).toHaveBeenNthCalledWith(1, 'TEAMCVSI');
    expect(onSelect).toHaveBeenNthCalledWith(2, 'all');
  });

  it('выбранный пункт отмечен aria-current и классом', () => {
    setup('TEAMCVSI');

    const current = screen.getByRole('button', { name: /TEAMCVSI/ });
    expect(current).toHaveAttribute('aria-current', 'page');
    expect(current).toHaveClass('side__item--sel');
    expect(screen.getByRole('button', { name: /Все задачи/ })).not.toHaveAttribute('aria-current');
  });

  it('«Управление областями» вызывает onManage', async () => {
    const { onManage } = setup('all');

    await userEvent.setup().click(screen.getByRole('button', { name: /Управление областями/ }));

    expect(onManage).toHaveBeenCalledTimes(1);
  });
});
