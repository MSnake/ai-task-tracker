import { useState } from 'react';

import type { AgentRun, AgentRunFilter } from '../api/types';
import { useActiveAgentRunCount, useAgentRuns, useDispatcherStatus, useStopAgentRun, useStopAllAgentRuns } from '../hooks';
import { attemptLabel, formatDateTime, formatDuration, limitExhausted } from '../utils/format';
import { AgentRunLog } from './AgentRunLog';
import { AgentRunStatusBadge } from './AgentRunStatusBadge';
import { ConfirmDialog } from './ConfirmDialog';
import { StopAllCross } from './StopAllCross';
import { StopCross } from './StopCross';

interface Props {
  onBack: () => void;
}

const FILTERS: { label: string; filter: AgentRunFilter }[] = [
  { label: 'Все', filter: {} },
  { label: 'Активные', filter: { active: true } },
  { label: 'Успешные', filter: { status: 'SUCCESS' } },
  { label: 'Ошибки', filter: { status: 'FAILED' } },
  { label: 'Остановленные', filter: { status: 'STOPPED' } },
];

const COLUMNS = 6;

/** Вердикт завершённой проверки: «замечаний нет» или «замечания»; пусто, если вердикта нет. */
function verdict(run: AgentRun): string | null {
  if (run.kind !== 'REVIEW' || run.active || run.reviewApproved === null || run.reviewApproved === undefined) {
    return null;
  }
  return run.reviewApproved ? 'вердикт: замечаний нет' : 'вердикт: замечания';
}

/** Строка под статусом: «код N» у завершённого запуска и «попытка N из M» у повтора. */
function statusDetails(run: AgentRun): string {
  const parts: string[] = [];
  if (!run.active && run.exitCode !== null && run.exitCode !== undefined) {
    parts.push(`код ${run.exitCode}`);
  }
  const attempt = attemptLabel(run);
  if (attempt) {
    parts.push(attempt);
  }
  return parts.join(' · ');
}

/** Страница «Запуски агентов»: таблица запусков, остановка и лог выбранного запуска. */
export function AgentRunsPage({ onBack }: Props) {
  const [filterIndex, setFilterIndex] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [stopId, setStopId] = useState<string | null>(null);
  const [stopAllOpen, setStopAllOpen] = useState(false);
  const { data, isLoading, isError } = useAgentRuns(FILTERS[filterIndex].filter);
  const stop = useStopAgentRun();
  const stopAll = useStopAllAgentRuns();
  const activeCount = useActiveAgentRunCount();
  const dispatcher = useDispatcherStatus();

  const runs = Array.isArray(data) ? data : [];
  const active = runs.filter((run) => run.active);
  const finished = runs.filter((run) => !run.active);
  const selected = runs.find((run) => run.id === selectedId) ?? null;

  const renderRow = (run: AgentRun) => (
    <tr
      key={run.id}
      className={run.id === selectedId ? 'is-selected' : undefined}
      tabIndex={0}
      onClick={() => setSelectedId(run.id === selectedId ? null : run.id)}
      onKeyDown={(event) => {
        if (event.key === 'Enter') {
          setSelectedId(run.id === selectedId ? null : run.id);
        }
      }}
    >
      <td>
        {run.taskKey && <div className="runs-table__key">{run.taskKey}</div>}
        <strong className="runs-table__title">
          {run.taskTitle ?? (run.taskId ? run.taskId : 'Все задачи с AI-исполнением')}
        </strong>
      </td>
      <td>
        <span className={run.kind === 'REVIEW' ? 'kind-badge kind-badge--review' : 'kind-badge'}>
          {run.kind === 'REVIEW' ? 'AI-Review' : 'Исполнение'}
        </span>
      </td>
      <td>
        {run.agentId}
        <div className="muted">{run.model ?? 'модель по умолчанию'}</div>
      </td>
      <td>
        <AgentRunStatusBadge run={run} />
        {statusDetails(run) && <div className="muted">{statusDetails(run)}</div>}
        {verdict(run) && <div className="muted">{verdict(run)}</div>}
        {limitExhausted(run) && <div className="muted">лимит исчерпан: ждёт изменения задачи</div>}
      </td>
      <td>
        {formatDateTime(run.startedAt)}
        <div className="muted">{formatDuration(run.startedAt, run.finishedAt)}</div>
      </td>
      <td className="runs-table__action">
        {run.active && <StopCross disabled={run.stopRequested} onClick={() => setStopId(run.id)} />}
      </td>
    </tr>
  );

  return (
    <div className="runs-page">
      <header className="app__header">
        <button type="button" className="btn btn--ghost runs-back" aria-label="Вернуться к доске" onClick={onBack}>
          <span aria-hidden="true">←</span> Доска
        </button>
      </header>
      <section className="runs">
        <div className="runs__bar">
          <h1>Запуски агентов</h1>
          {dispatcher.data?.enabled === true && <span className="runs-pill runs-pill--static is-on">автозапуск включён</span>}
          <div className="runs__filters">
            {FILTERS.map((item, index) => (
              <button
                key={item.label}
                type="button"
                className={index === filterIndex ? 'runs-pill is-on' : 'runs-pill'}
                aria-pressed={index === filterIndex}
                onClick={() => setFilterIndex(index)}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
        <div className="runs__body">
          <div className="runs__table">
            {isError && <div className="banner" role="alert">Не удалось загрузить запуски</div>}
            {isLoading && <p className="runs__empty">Загрузка…</p>}
            {!isLoading && runs.length === 0 && !isError && <p className="runs__empty">Запусков пока нет</p>}
            {runs.length > 0 && (
              <table className="runs-table">
                <thead>
                  <tr>
                    <th>Задача</th>
                    <th>Тип</th>
                    <th>Агент / модель</th>
                    <th>Статус</th>
                    <th>Запущен / длительность</th>
                    <th aria-label="Действия" className="runs-table__action">
                      {activeCount > 0 && <StopAllCross disabled={stopAll.isPending} onClick={() => setStopAllOpen(true)} />}
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {active.length > 0 && (
                    <tr className="runs-sep">
                      <td colSpan={COLUMNS}>Активные</td>
                    </tr>
                  )}
                  {active.map(renderRow)}
                  {finished.length > 0 && (
                    <tr className="runs-sep">
                      <td colSpan={COLUMNS}>Завершённые</td>
                    </tr>
                  )}
                  {finished.map(renderRow)}
                </tbody>
              </table>
            )}
          </div>
          {selected && <AgentRunLog key={selected.id} run={selected} onClose={() => setSelectedId(null)} />}
        </div>
      </section>
      {stopAllOpen && (
        <ConfirmDialog
          title="Остановить всех агентов?"
          description={`Будут остановлены все активные запуски (сейчас ${activeCount}), в том числе запущенные на других экземплярах. Задачи сохранят текущие статусы и не будут запущены автоматически, пока их не изменят.`}
          confirmLabel="Остановить всех"
          busy={stopAll.isPending}
          onCancel={() => setStopAllOpen(false)}
          onConfirm={() => {
            stopAll.mutate();
            setStopAllOpen(false);
          }}
        />
      )}
      {stopId && (
        <ConfirmDialog
          title="Остановить агента?"
          confirmLabel="Остановить"
          busy={stop.isPending}
          onCancel={() => setStopId(null)}
          onConfirm={() => {
            stop.mutate(stopId);
            setStopId(null);
          }}
        />
      )}
    </div>
  );
}
