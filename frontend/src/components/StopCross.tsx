import type { MouseEvent } from 'react';

interface Props {
  onClick: () => void;
  disabled?: boolean;
}

/** Красный крестик «от руки» для остановки агента; не открывает строку, в которой стоит. */
export function StopCross({ onClick, disabled = false }: Props) {
  return (
    <button
      type="button"
      className="stop-icon"
      aria-label="Остановить агента"
      title={disabled ? 'Остановка запрошена' : 'Остановить агента'}
      disabled={disabled}
      onClick={(event: MouseEvent) => {
        event.stopPropagation();
        onClick();
      }}
    >
      <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M3 2.6C5.2 5 8.6 8.9 13.2 13.3" />
        <path d="M13 2.2C10.2 5.4 6 9.6 2.7 13.6" />
      </svg>
    </button>
  );
}
