import { useState } from 'react';

import type { Question } from '../api/types';
import { formatDateTime } from '../utils/format';
import { ConfirmDialog } from './ConfirmDialog';

interface Props {
  questions: Question[];
  busy?: boolean;
  onAnswer: (questionId: string, answer: string) => void;
  onDeleteQuestion: (questionId: string) => void;
  onDeleteAnswer: (questionId: string) => void;
}

type Pending = { kind: 'question' | 'answer'; id: string } | null;

/** Журнал вопросов агента и ответов человека. */
export function QuestionLog({ questions, busy = false, onAnswer, onDeleteQuestion, onDeleteAnswer }: Props) {
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [pending, setPending] = useState<Pending>(null);

  const draftOf = (id: string) => drafts[id] ?? '';

  const submit = (id: string) => {
    const text = draftOf(id).trim();
    if (text) {
      onAnswer(id, text);
      setDrafts((current) => ({ ...current, [id]: '' }));
    }
  };

  const confirm = () => {
    if (pending?.kind === 'question') {
      onDeleteQuestion(pending.id);
    } else if (pending?.kind === 'answer') {
      onDeleteAnswer(pending.id);
    }
    setPending(null);
  };

  return (
    <section className="log" aria-label="Журнал вопросов">
      <h3 className="log__title">Вопросы агента</h3>
      {questions.length === 0 && <p className="log__empty">Вопросов пока нет</p>}
      <ul className="log__list">
        {questions.map((question) => (
          <li key={question.id} className="log__item">
            <div className="log__row">
              <span className="log__time">{formatDateTime(question.createTime)}</span>
              <button
                type="button"
                className="icon-btn"
                aria-label="Удалить вопрос"
                disabled={busy}
                onClick={() => setPending({ kind: 'question', id: question.id })}
              >
                ✕
              </button>
            </div>
            <p className="log__question">{question.text}</p>
            {question.answer ? (
              <div className="log__answer">
                <p className="log__answer-text">{question.answer}</p>
                <button
                  type="button"
                  className="icon-btn"
                  aria-label="Удалить ответ"
                  disabled={busy}
                  onClick={() => setPending({ kind: 'answer', id: question.id })}
                >
                  ✕
                </button>
              </div>
            ) : (
              <div className="log__form">
                <textarea
                  className="input"
                  rows={2}
                  aria-label="Ответ"
                  value={draftOf(question.id)}
                  onChange={(event) => setDrafts((current) => ({ ...current, [question.id]: event.target.value }))}
                />
                <button
                  type="button"
                  className="btn btn--primary"
                  disabled={busy || !draftOf(question.id).trim()}
                  onClick={() => submit(question.id)}
                >
                  Ответить
                </button>
              </div>
            )}
          </li>
        ))}
      </ul>
      {pending && (
        <ConfirmDialog
          title={pending.kind === 'question' ? 'Удалить вопрос?' : 'Удалить ответ?'}
          onConfirm={confirm}
          onCancel={() => setPending(null)}
        />
      )}
    </section>
  );
}
