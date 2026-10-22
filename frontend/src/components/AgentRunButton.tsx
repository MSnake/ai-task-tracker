import type { MouseEvent, PointerEvent } from 'react';

import runIcon from '../assets/agent-run.svg';

interface Props {
  label: string;
  onRun: () => void;
  busy?: boolean;
  size?: 'md' | 'sm';
}

/** Кнопка с картинкой «запустить агента». На карточке не должна начинать перетаскивание и открывать задачу. */
export function AgentRunButton({ label, onRun, busy = false, size = 'md' }: Props) {
  const stop = (event: PointerEvent | MouseEvent) => event.stopPropagation();

  return (
    <button
      type="button"
      className={`run-btn run-btn--${size}`}
      aria-label={label}
      title={label}
      disabled={busy}
      onPointerDown={stop}
      onKeyDown={(event) => event.stopPropagation()}
      onClick={(event) => {
        stop(event);
        onRun();
      }}
    >
      <img src={runIcon} alt="" />
    </button>
  );
}
