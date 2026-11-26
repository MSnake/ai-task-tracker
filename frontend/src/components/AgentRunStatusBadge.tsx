import type { AgentRun } from '../api/types';

interface Props {
  run: AgentRun;
}

/** Статус запуска; у активного запуска с запросом остановки — «останавливается…». */
export function AgentRunStatusBadge({ run }: Props) {
  if (run.active && run.stopRequested) {
    return <span className="st st--stopping">останавливается…</span>;
  }
  return <span className={`st st--${run.status.toLowerCase()}`}>{run.status}</span>;
}
