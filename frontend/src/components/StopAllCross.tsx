interface Props {
  onClick: () => void;
  disabled?: boolean;
}

/** Красный крестик в нарисованной от руки окружности (конец штриха истончается) для остановки всех агентов. */
export function StopAllCross({ onClick, disabled = false }: Props) {
  return (
    <button
      type="button"
      className="stop-icon stop-icon--all"
      aria-label="Остановить всех агентов"
      title="Остановить всех агентов"
      disabled={disabled}
      onClick={onClick}
    >
      <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path strokeWidth="1.5" d="M11 2.1C15.5 2.5 18.2 6.1 17.7 10.3C17.2 14.6 13.7 18 9.5 17.6C5.3 17.2 2.2 13.8 2.5 9.6" />
        <path strokeWidth="1.25" d="M2.5 9.6C2.8 5.8 5.6 3 9.2 2.9" />
        <path strokeWidth="0.85" d="M9.2 2.9C9.8 2.9 10.38 3 10.88 3.26" />
        <path strokeWidth="0.45" d="M10.88 3.26C11.38 3.53 11.8 3.95 12.1 4.6" />
        <path strokeWidth="2" d="M7.2 6.9C9 8.8 11 11 12.9 13.1" />
        <path strokeWidth="2" d="M12.7 6.7C10.9 8.9 8.8 11.1 7 13.2" />
      </svg>
    </button>
  );
}
