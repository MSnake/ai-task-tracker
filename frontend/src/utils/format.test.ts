import { formatDuration } from './format';

describe('formatDuration', () => {
  const start = '2026-11-26T18:00:00Z';

  it('меньше минуты: секунды', () => {
    expect(formatDuration(start, '2026-11-26T18:00:42Z')).toBe('42 с');
  });

  it('минуты и секунды с ведущим нулём', () => {
    expect(formatDuration(start, '2026-11-26T18:12:08Z')).toBe('12 м 08 с');
  });

  it('часы и минуты', () => {
    expect(formatDuration(start, '2026-11-26T19:05:30Z')).toBe('1 ч 05 м');
  });

  it('без конца считает до «сейчас»', () => {
    expect(formatDuration(start, null, new Date('2026-11-26T18:01:05Z'))).toBe('1 м 05 с');
  });

  it('не уходит в минус при расхождении часов', () => {
    expect(formatDuration(start, '2026-11-26T17:59:00Z')).toBe('0 с');
  });
});
