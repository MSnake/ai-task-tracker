import { useEffect, useState } from 'react';

import { useSaveTask, useTask, useTaskActions } from '../hooks';
import { formatDateTime, formatDueDate } from '../utils/format';
import { AgentPanel } from './AgentPanel';
import { AiReviewToggle } from './AiReviewToggle';
import { ArtifactList } from './ArtifactList';
import { ConfirmDialog } from './ConfirmDialog';
import { Markdown } from './Markdown';
import { QuestionLog } from './QuestionLog';
import { TaskCommentList } from './TaskCommentList';
import { TaskForm } from './TaskForm';
import type { TaskFormValues } from './TaskForm';
import { ModeBadge } from './ModeBadge';
import { TaskIcon } from './TaskIcon';
import { useToast } from './Toast';

interface Props {
  taskId: string;
  onClose: () => void;
}

const STATUS_TITLES: Record<string, string> = {
  BACKLOG: 'Backlog',
  ANALYSE: 'Analyse',
  IN_PROGRESS: 'In Progress',
  CHECKING: 'Checking',
  DONE: 'Done',
  REVISION: 'Revision',
};

/** Полная карточка задачи: описание, журнал вопросов, редактирование и удаление. */
export function TaskModal({ taskId, onClose }: Props) {
  const { data: task, isError, refetch } = useTask(taskId);
  const actions = useTaskActions(taskId);
  const save = useSaveTask();
  const notify = useToast();
  const [editing, setEditing] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !confirmDelete) {
        onClose();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose, confirmDelete]);

  const fail = (error: unknown) => notify(error instanceof Error ? error.message : 'Не удалось выполнить действие');

  const handleSave = (values: TaskFormValues) => {
    save.mutate(
      {
        id: taskId,
        input: {
          title: values.title,
          description: values.description,
          dueDate: values.dueDate,
          aiExecution: values.aiExecution,
          aiCheck: values.aiCheck,
          solution: values.solution,
        },
        icon: values.icon,
      },
      { onSuccess: () => setEditing(false), onError: fail },
    );
  };

  const handleDelete = () => {
    actions.deleteTask.mutate(undefined, {
      onSuccess: () => {
        setConfirmDelete(false);
        onClose();
      },
      onError: (error) => {
        setConfirmDelete(false);
        fail(error);
      },
    });
  };

  const artifactBusy =
    actions.uploadArtifact.isPending || actions.addLink.isPending || actions.deleteArtifact.isPending;

  const busy = actions.answer.isPending || actions.deleteAnswer.isPending || actions.deleteQuestion.isPending;

  return (
    <div className="overlay" role="presentation" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <div className="dialog dialog--wide" role="dialog" aria-modal="true" aria-label="Карточка задачи">
        <button type="button" className="icon-btn dialog__close" aria-label="Закрыть" onClick={onClose}>
          ✕
        </button>
        {isError && (
          <div className="banner" role="alert">
            Не удалось загрузить задачу
            <button type="button" className="btn btn--ghost" onClick={() => refetch()}>
              Повторить
            </button>
          </div>
        )}
        {!task && !isError && <div className="skeleton skeleton--tall" />}
        {task && editing && (
          <>
            <h2 className="dialog__title">Редактировать</h2>
            <TaskForm task={task} busy={save.isPending} onSubmit={handleSave} onCancel={() => setEditing(false)} />
          </>
        )}
        {task && !editing && (
          <>
            <header className="task-view__head">
              <TaskIcon task={task} size="lg" />
              <div>
                {task.key && <div className="task-view__key">{task.key}</div>}
                <h2 className="dialog__title">{task.title}</h2>
                <div className="task-view__controls">
                  <div className="task-view__controls-row">
                    <span className="chip">{STATUS_TITLES[task.status]}</span>
                    <ModeBadge aiExecution={task.aiExecution} />
                    <AgentPanel task={task} />
                  </div>
                  {task.aiExecution !== false && <AiReviewToggle task={task} />}
                </div>
              </div>
            </header>
            <dl className="task-view__meta">
              <div>
                <dt>Создана</dt>
                <dd>{formatDateTime(task.createTime)}</dd>
              </div>
              <div>
                <dt>Изменена</dt>
                <dd>{formatDateTime(task.lastModifyTime)}</dd>
              </div>
              <div>
                <dt>Дедлайн</dt>
                <dd>{task.dueDate ? formatDueDate(task.dueDate) : '—'}</dd>
              </div>
            </dl>
            <p className="task-view__description">{task.description || 'Описание не заполнено'}</p>
            <section className="solution" aria-label="Решение">
              <h3 className="log__title">Решение</h3>
              {task.solution?.trim() ? (
                <Markdown>{task.solution}</Markdown>
              ) : (
                <p className="log__empty">Решение пока не заполнено</p>
              )}
            </section>
            <TaskCommentList
              comments={task.comments ?? []}
              busy={actions.addComment.isPending || actions.deleteComment.isPending}
              onAdd={(text) => actions.addComment.mutate(text, { onError: fail })}
              onDelete={(id) => actions.deleteComment.mutate(id, { onError: fail })}
            />
            <ArtifactList
              artifacts={task.artifacts ?? []}
              busy={artifactBusy}
              onUpload={(file) => actions.uploadArtifact.mutate(file, { onError: fail })}
              onAddLink={(url, name) => actions.addLink.mutate({ url, name }, { onError: fail })}
              onDelete={(id) => actions.deleteArtifact.mutate(id, { onError: fail })}
            />
            <QuestionLog
              questions={task.questions ?? []}
              busy={busy}
              onAnswer={(id, answer) => actions.answer.mutate({ id, answer }, { onError: fail })}
              onDeleteQuestion={(id) => actions.deleteQuestion.mutate(id, { onError: fail })}
              onDeleteAnswer={(id) => actions.deleteAnswer.mutate(id, { onError: fail })}
            />
            <div className="dialog__actions">
              <button type="button" className="btn btn--ghost" onClick={() => setConfirmDelete(true)}>
                Удалить
              </button>
              <button type="button" className="btn btn--primary" onClick={() => setEditing(true)}>
                Редактировать
              </button>
            </div>
          </>
        )}
        {confirmDelete && (
          <ConfirmDialog
            title="Удалить задачу?"
            busy={actions.deleteTask.isPending}
            onConfirm={handleDelete}
            onCancel={() => setConfirmDelete(false)}
          />
        )}
      </div>
    </div>
  );
}
