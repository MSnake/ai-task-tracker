import { render, screen } from '@testing-library/react';

import { TaskIcon } from './TaskIcon';

describe('TaskIcon', () => {
  it('для задачи с AI-исполнением без иконки показывает «AI и знак вопроса»', () => {
    render(<TaskIcon task={{ iconType: 'DEFAULT', aiExecution: true }} />);

    expect(screen.getByTestId('task-icon').querySelector('img')?.getAttribute('data-default')).toBe('ai');
  });

  it('для задачи с ручным исполнением без иконки показывает «человек и знак вопроса»', () => {
    render(<TaskIcon task={{ iconType: 'DEFAULT', aiExecution: false }} />);

    expect(screen.getByTestId('task-icon').querySelector('img')?.getAttribute('data-default'))
      .toBe('manual');
  });

  it('эмодзи не зависит от исполнения', () => {
    render(<TaskIcon task={{ iconType: 'EMOJI', iconEmoji: '🚀', aiExecution: false }} />);

    expect(screen.getByText('🚀')).toBeInTheDocument();
  });
});
