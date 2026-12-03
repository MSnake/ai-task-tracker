import { makeTask } from '../test/fixtures';
import { reviewState } from './review';

describe('reviewState', () => {
  it('в Checking: проверяет AI-Reviewer, если идёт проверка, иначе ждёт проверки', () => {
    expect(reviewState(makeTask({ status: 'CHECKING', aiCheck: true }), true)).toBe('проверяет AI-Reviewer');
    expect(reviewState(makeTask({ status: 'CHECKING', aiCheck: true }), false)).toBe('ждёт проверки');
    expect(reviewState(makeTask({ status: 'CHECKING', aiCheck: false }), false)).toBe('ждёт проверки');
  });

  it('в Analyse после замечаний — есть замечания проверки', () => {
    expect(reviewState(makeTask({ status: 'ANALYSE', reviewRejected: true }), false)).toBe('есть замечания проверки');
    expect(reviewState(makeTask({ status: 'ANALYSE', reviewRejected: false }), false)).toBeNull();
  });

  it('в остальных статусах состояния нет', () => {
    expect(reviewState(makeTask({ status: 'IN_PROGRESS', aiCheck: true }), false)).toBeNull();
    expect(reviewState(makeTask({ status: 'DONE', aiCheck: true, reviewRejected: true }), false)).toBeNull();
  });
});
