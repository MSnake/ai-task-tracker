interface Props {
  title: string;
  /** Пояснение под заголовком. */
  description?: string;
  onConfirm: () => void;
  onCancel: () => void;
  confirmLabel?: string;
  busy?: boolean;
}

/** Диалог подтверждения опасного действия. */
export function ConfirmDialog({ title, description, onConfirm, onCancel, busy = false, confirmLabel = 'Удалить' }: Props) {
  return (
    <div className="overlay overlay--top" role="presentation">
      <div className="dialog dialog--small" role="alertdialog" aria-modal="true" aria-label={title}>
        <h3 className="dialog__title">{title}</h3>
        {description && <p className="dialog__text">{description}</p>}
        <div className="dialog__actions">
          <button type="button" className="btn btn--ghost" onClick={onCancel} disabled={busy}>
            Отмена
          </button>
          <button type="button" className="btn btn--dark" onClick={onConfirm} disabled={busy}>
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
