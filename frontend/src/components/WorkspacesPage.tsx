import { useEffect, useState } from 'react';

import type { Workspace } from '../api/types';
import { useDeleteWorkspace, useSaveWorkspace, useWorkspaces } from '../hooks';
import { ConfirmDialog } from './ConfirmDialog';
import { useToast } from './Toast';
import { WorkspaceForm } from './WorkspaceForm';
import type { WorkspaceFormValues } from './WorkspaceForm';

interface Props {
  onBack: () => void;
}

type Editing = { workspace?: Workspace } | null;

/** Экран управления рабочими областями: список, создание, изменение, удаление, область по умолчанию. */
export function WorkspacesPage({ onBack }: Props) {
  const { data, isLoading, isError } = useWorkspaces();
  const save = useSaveWorkspace();
  const remove = useDeleteWorkspace();
  const notify = useToast();
  const [editing, setEditing] = useState<Editing>(null);
  const [deleting, setDeleting] = useState<Workspace | null>(null);

  const workspaces = Array.isArray(data) ? data : [];

  useEffect(() => {
    if (!editing) {
      return undefined;
    }
    const onKey = (event: KeyboardEvent) => event.key === 'Escape' && setEditing(null);
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [editing]);

  const submit = (values: WorkspaceFormValues) => {
    save.mutate(
      { id: editing?.workspace?.id, input: values },
      {
        onSuccess: () => setEditing(null),
        onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось сохранить рабочую область'),
      },
    );
  };

  const makeDefault = (workspace: Workspace) =>
    save.mutate(
      { id: workspace.id, input: { isDefault: true } },
      { onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось назначить область по умолчанию') },
    );

  const deleteHint = (workspace: Workspace) => {
    if (workspace.isDefault) {
      return 'Нельзя удалить область по умолчанию';
    }
    return workspace.tasksCount > 0 ? 'Нельзя удалить область, в которой есть задачи' : `Удалить ${workspace.code}`;
  };

  return (
    <div className="runs-page">
      <header className="app__header">
        <button type="button" className="btn btn--ghost runs-back" aria-label="Вернуться к доске" onClick={onBack}>
          <span aria-hidden="true">←</span> Доска
        </button>
      </header>
      <section className="runs">
        <div className="runs__bar">
          <h1>Рабочие области</h1>
          <button type="button" className="btn btn--primary workspaces__new" onClick={() => setEditing({})}>
            Новая область
          </button>
        </div>
        <div className="runs__table">
          {isError && (
            <div className="banner" role="alert">
              Не удалось загрузить рабочие области
            </div>
          )}
          {isLoading && <p className="runs__empty">Загрузка…</p>}
          {!isLoading && workspaces.length === 0 && !isError && <p className="runs__empty">Рабочих областей пока нет</p>}
          {workspaces.length > 0 && (
            <table className="runs-table">
              <thead>
                <tr>
                  <th>По умолч.</th>
                  <th>Код</th>
                  <th>Название</th>
                  <th>Описание</th>
                  <th>AI исполнение</th>
                  <th>AI-Review</th>
                  <th>Задач</th>
                  <th aria-label="Действия" />
                </tr>
              </thead>
              <tbody>
                {workspaces.map((workspace) => (
                  <tr key={workspace.id}>
                    <td>
                      {workspace.isDefault ? (
                        <span className="side__star" title="Область по умолчанию">
                          ★
                        </span>
                      ) : (
                        <button
                          type="button"
                          className="icon-btn"
                          aria-label={`Сделать областью по умолчанию: ${workspace.code}`}
                          title="Сделать областью по умолчанию"
                          onClick={() => makeDefault(workspace)}
                        >
                          ☆
                        </button>
                      )}
                    </td>
                    <td>
                      <b>{workspace.code}</b>
                    </td>
                    <td>{workspace.name}</td>
                    <td className="muted">{workspace.description || '—'}</td>
                    <td>{workspace.aiExecution === false ? 'нет' : 'да'}</td>
                    <td>{workspace.aiCheck ? 'да' : 'нет'}</td>
                    <td>{workspace.tasksCount}</td>
                    <td className="runs-table__action">
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label={`Изменить ${workspace.code}`}
                        title="Изменить"
                        onClick={() => setEditing({ workspace })}
                      >
                        ✎
                      </button>
                      <button
                        type="button"
                        className="icon-btn"
                        aria-label={`Удалить ${workspace.code}`}
                        title={deleteHint(workspace)}
                        disabled={workspace.isDefault || workspace.tasksCount > 0}
                        onClick={() => setDeleting(workspace)}
                      >
                        🗑
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </section>
      {editing && (
        <div className="overlay" role="presentation" onMouseDown={(event) => event.target === event.currentTarget && setEditing(null)}>
          <div className="dialog" role="dialog" aria-modal="true" aria-label={editing.workspace ? 'Изменить область' : 'Новая рабочая область'}>
            <h2 className="dialog__title">{editing.workspace ? `Изменить область ${editing.workspace.code}` : 'Новая рабочая область'}</h2>
            <WorkspaceForm
              workspace={editing.workspace}
              busy={save.isPending}
              onSubmit={submit}
              onCancel={() => setEditing(null)}
            />
          </div>
        </div>
      )}
      {deleting && (
        <ConfirmDialog
          title={`Удалить рабочую область ${deleting.code}?`}
          busy={remove.isPending}
          onCancel={() => setDeleting(null)}
          onConfirm={() => {
            remove.mutate(deleting.id);
            setDeleting(null);
          }}
        />
      )}
    </div>
  );
}
