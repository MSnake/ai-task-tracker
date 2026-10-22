import { render, screen } from '@testing-library/react';

import { TaskIcon } from './TaskIcon';

describe('TaskIcon', () => {
  it('для не-Manual задачи без иконки показывает «AI и знак вопроса»', () => {
    render(<TaskIcon task={{ iconType: 'DEFAULT', manual: false }} />);

    expect(screen.getByTestId('task-icon').querySelector('img')?.getAttribute('data-default')).toBe('ai');
  });

  it('для Manual-задачи без иконки показывает «человек и знак вопроса»', () => {
    render(<TaskIcon task={{ iconType: 'DEFAULT', manual: true }} />);

    expect(screen.getByTestId('task-icon').querySelector('img')?.getAttribute('data-default'))
      .toBe('manual');
  });

  it('эмодзи не зависит от метки Manual', () => {
    render(<TaskIcon task={{ iconType: 'EMOJI', iconEmoji: '🚀', manual: true }} />);

    expect(screen.getByText('🚀')).toBeInTheDocument();
  });
});
