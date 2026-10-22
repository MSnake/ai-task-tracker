import { render, screen } from '@testing-library/react';

import { Markdown } from './Markdown';

describe('Markdown', () => {
  it('отображает заголовки, списки, выделение и таблицы по правилам Markdown', () => {
    render(
      <Markdown>{'## Итог\n\n- первый\n- второй\n\n**важно** и `код`\n\n| a | b |\n|---|---|\n| 1 | 2 |'}</Markdown>,
    );

    expect(screen.getByRole('heading', { level: 2, name: 'Итог' })).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(2);
    expect(screen.getByText('важно').tagName).toBe('STRONG');
    expect(screen.getByText('код').tagName).toBe('CODE');
    expect(screen.getByRole('table')).toBeInTheDocument();
  });

  it('ссылки открываются в новой вкладке', () => {
    render(<Markdown>{'[сайт](https://example.com/)'}</Markdown>);

    const link = screen.getByRole('link', { name: 'сайт' });
    expect(link).toHaveAttribute('href', 'https://example.com/');
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', expect.stringContaining('noopener'));
  });

  it('не выполняет сырой HTML и опасные ссылки', () => {
    const { container } = render(<Markdown>{'<script>alert(1)</script>\n\n[x](javascript:alert(1))'}</Markdown>);

    expect(container.querySelector('script')).toBeNull();
    const link = container.querySelector('a');
    expect(link?.getAttribute('href') ?? '').not.toContain('javascript');
  });
});
