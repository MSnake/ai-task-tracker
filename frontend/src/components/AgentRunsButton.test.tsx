import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import { AgentRunsButton } from './AgentRunsButton';

describe('AgentRunsButton', () => {
  it('показывает значок списка с подписью и бейдж активных запусков', () => {
    render(<AgentRunsButton activeCount={2} onClick={() => undefined} />);

    expect(screen.getByRole('button', { name: 'Запуски агентов' })).toHaveTextContent('Запуски агентов');
    expect(screen.getByText('2')).toHaveClass('list-btn__dot');
  });

  it('без активных запусков бейджа нет, клик вызывает обработчик', async () => {
    const onClick = vi.fn();
    render(<AgentRunsButton activeCount={0} onClick={onClick} />);

    await userEvent.click(screen.getByRole('button', { name: 'Запуски агентов' }));

    expect(onClick).toHaveBeenCalledTimes(1);
    expect(document.querySelector('.list-btn__dot')).toBeNull();
  });
});
