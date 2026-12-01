import { makeRun } from '../test/fixtures';
import { attemptLabel, attemptText, formatDuration, limitExhausted } from './format';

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

describe('attemptText / attemptLabel', () => {
  it('первая попытка: ничего не показываем', () => {
    expect(attemptText(makeRun({ attempt: 1, maxAttempts: 3 }))).toBeNull();
    expect(attemptLabel(makeRun({ attempt: 1, maxAttempts: 3 }))).toBeNull();
  });

  it('повтор с лимитом: «N из M»', () => {
    expect(attemptText(makeRun({ attempt: 2, maxAttempts: 3 }))).toBe('2 из 3');
    expect(attemptLabel(makeRun({ attempt: 2, maxAttempts: 3 }))).toBe('попытка 2 из 3');
  });

  it('повтор без лимита: только номер', () => {
    expect(attemptLabel(makeRun({ attempt: 2 }))).toBe('попытка 2');
  });

  it('без номера попытки (старый ответ API): ничего не показываем', () => {
    expect(attemptLabel(makeRun({}))).toBeNull();
  });
});

describe('limitExhausted', () => {
  it('FAILED на последней попытке — лимит исчерпан', () => {
    expect(limitExhausted(makeRun({ status: 'FAILED', active: false, attempt: 3, maxAttempts: 3 }))).toBe(true);
  });

  it('FAILED до лимита, STOPPED и запуск без лимита — не исчерпан', () => {
    expect(limitExhausted(makeRun({ status: 'FAILED', active: false, attempt: 2, maxAttempts: 3 }))).toBe(false);
    expect(limitExhausted(makeRun({ status: 'STOPPED', active: false, attempt: 3, maxAttempts: 3 }))).toBe(false);
    expect(limitExhausted(makeRun({ status: 'FAILED', active: false, attempt: 3 }))).toBe(false);
  });

  it('при лимите 1 (повтор выключен) обычный сбой не считается исчерпанием лимита', () => {
    expect(limitExhausted(makeRun({ status: 'FAILED', active: false, attempt: 1, maxAttempts: 1 }))).toBe(false);
  });
});
