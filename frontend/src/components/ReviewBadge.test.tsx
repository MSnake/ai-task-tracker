import { render, screen } from '@testing-library/react';

import { ReviewBadge } from './ReviewBadge';

describe('ReviewBadge', () => {
  it('для aiCheck = true показывает «AI-Review»', () => {
    render(<ReviewBadge aiCheck />);

    expect(screen.getByText('AI-Review')).toHaveClass('review-badge', 'review-badge--ai');
  });

  it.each([false, null, undefined])('для aiCheck = %s показывает «Manual Check»', (value) => {
    render(<ReviewBadge aiCheck={value} />);

    expect(screen.getByText('Manual Check')).toHaveClass('review-badge', 'review-badge--manual');
  });
});
