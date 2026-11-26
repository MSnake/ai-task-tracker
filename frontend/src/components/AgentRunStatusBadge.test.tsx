import { render, screen } from '@testing-library/react';

import { makeRun } from '../test/fixtures';
import { AgentRunStatusBadge } from './AgentRunStatusBadge';

describe('AgentRunStatusBadge', () => {
  it.each([
    ['RUNNING', true],
    ['SUCCESS', false],
    ['FAILED', false],
    ['STOPPED', false],
  ] as const)('показывает статус %s', (status, active) => {
    render(<AgentRunStatusBadge run={makeRun({ status, active })} />);

    expect(screen.getByText(status)).toHaveClass(`st--${status.toLowerCase()}`);
  });

  it('активный запуск с запросом остановки показывает «останавливается…»', () => {
    render(<AgentRunStatusBadge run={makeRun({ stopRequested: true })} />);

    expect(screen.getByText('останавливается…')).toHaveClass('st--stopping');
    expect(screen.queryByText('RUNNING')).not.toBeInTheDocument();
  });
});
