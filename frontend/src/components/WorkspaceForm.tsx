import { useState } from 'react';
import type { FormEvent } from 'react';

import type { Workspace } from '../api/types';

/** Код области: заглавная латинская буква и до 9 заглавных букв или цифр. */
export const WORKSPACE_CODE_PATTERN = /^[A-Z][A-Z0-9]{0,9}$/;

export interface WorkspaceFormValues {
  /** Код передаётся только при создании: после создания он не меняется. */
  code?: string;
  name: string;
  description: string;
  aiExecution: boolean;
  aiCheck: boolean;
  isDefault: boolean;
}

interface Props {
  workspace?: Workspace;
  busy?: boolean;
  onSubmit: (values: WorkspaceFormValues) => void;
  onCancel: () => void;
}

/** Форма создания и изменения рабочей области; код и «Владелец» недоступны для редактирования. */
export function WorkspaceForm({ workspace, busy = false, onSubmit, onCancel }: Props) {
  const [code, setCode] = useState(workspace?.code ?? '');
  const [name, setName] = useState(workspace?.name ?? '');
  const [description, setDescription] = useState(workspace?.description ?? '');
  const [aiExecution, setAiExecution] = useState(workspace?.aiExecution ?? true);
  const [aiCheck, setAiCheck] = useState(workspace?.aiCheck ?? false);
  const [isDefault, setIsDefault] = useState(workspace?.isDefault ?? false);
  const [codeError, setCodeError] = useState('');
  const [nameError, setNameError] = useState('');

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    const codeInvalid = !workspace && !WORKSPACE_CODE_PATTERN.test(code);
    setCodeError(
      codeInvalid ? 'Код области: заглавные латинские буквы и цифры, первая — буква, не длиннее 10 символов' : '',
    );
    setNameError(name.trim() ? '' : 'Название области обязательно');
    if (codeInvalid || !name.trim()) {
      return;
    }
    onSubmit({
      ...(workspace ? {} : { code }),
      name: name.trim(),
      description,
      aiExecution,
      aiCheck,
      isDefault,
    });
  };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <div className="field">
        <label className="field__label" htmlFor="workspace-code">
          Код
        </label>
        <input
          id="workspace-code"
          className="input"
          value={code}
          maxLength={10}
          disabled={Boolean(workspace)}
          onChange={(event) => setCode(event.target.value.toUpperCase())}
        />
        {!workspace && <span className="field__hint">Задаётся один раз и не меняется: из него строятся ключи задач (TEAM-1)</span>}
        {codeError && (
          <span className="field__error" role="alert">
            {codeError}
          </span>
        )}
      </div>
      <div className="field">
        <label className="field__label" htmlFor="workspace-name">
          Название
        </label>
        <input
          id="workspace-name"
          className="input"
          value={name}
          maxLength={128}
          onChange={(event) => setName(event.target.value)}
        />
        {nameError && (
          <span className="field__error" role="alert">
            {nameError}
          </span>
        )}
      </div>
      <label className="field">
        <span className="field__label">Описание</span>
        <textarea className="input" rows={3} value={description} onChange={(event) => setDescription(event.target.value)} />
      </label>
      <label className="field">
        <span className="field__label">Владелец</span>
        <input className="input" value="" disabled placeholder="Пока недоступно" readOnly />
      </label>
      <label className="check">
        <input type="checkbox" checked={aiExecution} onChange={(event) => setAiExecution(event.target.checked)} />
        <span>Новые задачи по-умолчанию для AI исполнения</span>
      </label>
      <label className="check">
        <input type="checkbox" checked={aiCheck} onChange={(event) => setAiCheck(event.target.checked)} />
        <span>Новые задачи по-умолчанию с AI-Review</span>
      </label>
      <label className="check">
        <input
          type="checkbox"
          checked={isDefault}
          disabled={workspace?.isDefault}
          onChange={(event) => setIsDefault(event.target.checked)}
        />
        <span>
          Область по умолчанию <span className="field__hint">- открывается первой на главной странице</span>
        </span>
      </label>
      <div className="dialog__actions">
        <button type="button" className="btn btn--ghost" onClick={onCancel} disabled={busy}>
          Отмена
        </button>
        <button type="submit" className="btn btn--primary" disabled={busy}>
          Сохранить
        </button>
      </div>
    </form>
  );
}
