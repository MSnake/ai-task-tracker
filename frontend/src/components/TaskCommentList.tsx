import { useState } from 'react';

import type { TaskComment } from '../api/types';
import { formatDateTime } from '../utils/format';
import { ConfirmDialog } from './ConfirmDialog';

interface Props {
  comments: TaskComment[];
  busy?: boolean;
  onAdd: (text: string) => void;
  onDelete: (commentId: string) => void;
}

const AUTHORS: Record<TaskComment['authorType'], string> = {
  HUMAN: 'Человек',
  AI_REVIEWER: 'AI-Reviewer',
};

/** Комментарии к задаче: человека и вердикты AI-Reviewer; вердикт удалить нельзя. */
export function TaskCommentList({ comments, busy = false, onAdd, onDelete }: Props) {
  const [draft, setDraft] = useState('');
  const [pendingId, setPendingId] = useState<string | null>(null);

  const submit = () => {
    const text = draft.trim();
    if (text) {
      onAdd(text);
      setDraft('');
    }
  };

  const confirmDelete = () => {
    if (pendingId) {
      onDelete(pendingId);
    }
    setPendingId(null);
  };

  return (
    <section className="log comments" aria-label="Комментарии">
      <h3 className="log__title">Комментарии</h3>
      {comments.length === 0 && <p className="log__empty">Комментариев пока нет</p>}
      <ul className="log__list">
        {comments.map((comment) => (
          <li
            key={comment.id}
            className={`log__item comment${
              comment.kind === 'REVIEW_REJECTED' ? ' comment--rejected' : comment.kind === 'REVIEW_OK' ? ' comment--ok' : ''
            }`}
          >
            <div className="log__row">
              <span className={`comment__who${comment.authorType === 'AI_REVIEWER' ? ' comment__who--reviewer' : ''}`}>
                {AUTHORS[comment.authorType]}
              </span>
              <span className="log__time">{formatDateTime(comment.createTime)}</span>
              {comment.kind === 'COMMENT' && (
                <button
                  type="button"
                  className="icon-btn"
                  aria-label="Удалить комментарий"
                  disabled={busy}
                  onClick={() => setPendingId(comment.id)}
                >
                  ✕
                </button>
              )}
            </div>
            <p className="comment__text">{comment.text}</p>
          </li>
        ))}
      </ul>
      <div className="log__form">
        <textarea
          className="input"
          rows={2}
          aria-label="Новый комментарий"
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
        />
        <button type="button" className="btn btn--primary" disabled={busy || !draft.trim()} onClick={submit}>
          Добавить комментарий
        </button>
      </div>
      {pendingId && (
        <ConfirmDialog title="Удалить комментарий?" onConfirm={confirmDelete} onCancel={() => setPendingId(null)} />
      )}
    </section>
  );
}
