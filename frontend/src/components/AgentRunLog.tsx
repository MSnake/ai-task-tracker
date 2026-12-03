import { useEffect, useRef, useState } from 'react';

import type { AgentRun } from '../api/types';
import { useAgentRunLog, useStopAgentRun } from '../hooks';
import { attemptText, formatDateTime } from '../utils/format';
import { AgentRunStatusBadge } from './AgentRunStatusBadge';
import { ConfirmDialog } from './ConfirmDialog';

interface Props {
  run: AgentRun;
  onClose: () => void;
}

/** Панель запуска агента: метаданные, кнопка остановки и хвост лога (у активного запуска обновляется). */
export function AgentRunLog({ run, onClose }: Props) {
  const { data, isError } = useAgentRunLog(run.id, run.active);
  const stop = useStopAgentRun();
  const [confirming, setConfirming] = useState(false);
  const [follow, setFollow] = useState(true);
  const body = useRef<HTMLPreElement>(null);

  useEffect(() => {
    if (follow && body.current) {
      body.current.scrollTop = body.current.scrollHeight;
    }
  }, [data, follow]);

  const model = run.model ? ` · ${run.model}` : '';

  return (
    <aside className="run-log" aria-label="Лог запуска агента">
      <div className="run-log__head">
        <div className="run-log__title">
          <h3>{run.taskTitle ?? 'Все задачи с AI-исполнением'}</h3>
          <AgentRunStatusBadge run={run} />
          <button type="button" className="icon-btn" aria-label="Закрыть лог" onClick={onClose}>
            ✕
          </button>
        </div>
        <div className="run-log__meta">
          <span>
            Тип: <b>{run.kind === 'REVIEW' ? 'AI-Review' : 'Исполнение'}</b>
            {run.kind === 'REVIEW' && run.reviewApproved !== null && run.reviewApproved !== undefined && (
              <>
                {' · '}Вердикт: <b>{run.reviewApproved ? 'замечаний нет' : 'замечания'}</b>
              </>
            )}
          </span>
          <span>
            Агент: <b>{run.agentId}</b>
            {model}
          </span>
          <span>
            pid: <b className="mono">{run.pid ?? '—'}</b>
          </span>
          <span>
            Запущен: <b>{formatDateTime(run.startedAt)}</b>
          </span>
          <span>
            Экземпляр: <b className="mono">{run.instanceId}</b>
          </span>
          <span>
            {attemptText(run) && (
              <>
                Попытка: <b>{attemptText(run)}</b> ·{' '}
              </>
            )}
            active: <b>{String(run.active)}</b>
          </span>
          {run.directoryPath && (
            <span className="mono run-log__file" title="Каталог задачи">
              {run.directoryPath}
            </span>
          )}
          <span className="mono run-log__file">{run.logFile}</span>
        </div>
        {run.error && <div className="run-log__error">{run.error}</div>}
        {run.active && (
          <div className="run-log__actions">
            <button
              type="button"
              className="btn btn--dark btn--sm"
              disabled={run.stopRequested || stop.isPending}
              onClick={() => setConfirming(true)}
            >
              Остановить
            </button>
          </div>
        )}
      </div>
      <pre className="run-log__body" ref={body}>
        {isError ? 'Не удалось загрузить лог' : (data ?? '')}
      </pre>
      <div className="run-log__foot">
        {run.active && <span className="run-log__live">обновляется</span>}
        <span>показан хвост лога</span>
        <label className="run-log__follow">
          <input type="checkbox" checked={follow} onChange={(event) => setFollow(event.target.checked)} /> следить за
          концом
        </label>
      </div>
      {confirming && (
        <ConfirmDialog
          title="Остановить агента?"
          confirmLabel="Остановить"
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            stop.mutate(run.id);
            setConfirming(false);
          }}
        />
      )}
    </aside>
  );
}
